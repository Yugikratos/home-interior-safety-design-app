package com.homeinterior.service;

import com.homeinterior.dto.ProjectDtos.FurnitureResponse;
import com.homeinterior.dto.ProjectDtos.LayoutScoreBreakdown;
import com.homeinterior.dto.ProjectDtos.LayoutSuggestionResponse;
import com.homeinterior.dto.ProjectDtos.RoomLayoutScoreResponse;
import com.homeinterior.exception.ApiNotFoundException;
import com.homeinterior.model.FurnitureItem;
import com.homeinterior.model.Room;
import com.homeinterior.repository.FurnitureItemRepository;
import com.homeinterior.repository.RoomRepository;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LayoutScoringService {
    private static final int GRID_SIZE = 24;
    private static final double OVERLAP_WARNING_THRESHOLD = 0.18;
    private static final double WALL_ALIGNMENT_THRESHOLD = 8.0;

    private final RoomRepository roomRepository;
    private final FurnitureItemRepository furnitureItemRepository;
    private final ProjectService projectService;

    public LayoutScoringService(RoomRepository roomRepository, FurnitureItemRepository furnitureItemRepository, ProjectService projectService) {
        this.roomRepository = roomRepository;
        this.furnitureItemRepository = furnitureItemRepository;
        this.projectService = projectService;
    }

    public RoomLayoutScoreResponse scoreRoom(Long projectId, Long roomId, String email) {
        projectService.detail(projectId, email);
        Room room = ownedRoom(projectId, roomId);
        return score(room, furnitureItemRepository.findByRoomIdOrderByIdAsc(roomId));
    }

    @Transactional
    public List<FurnitureResponse> optimizeRoomLayout(Long projectId, Long roomId, String email) {
        projectService.detail(projectId, email);
        Room room = ownedRoom(projectId, roomId);
        List<FurnitureItem> current = furnitureItemRepository.findByRoomIdOrderByIdAsc(roomId);
        List<List<FurnitureItem>> candidates = optimizerCandidates(room, current);
        List<FurnitureItem> best = candidates.stream()
                .max(Comparator.comparingDouble(candidate -> score(room, candidate).overallScore()))
                .orElse(current);
        furnitureItemRepository.deleteAll(current);
        return best.stream()
                .map(item -> cloneForRoom(item, room))
                .map(furnitureItemRepository::save)
                .map(this::toFurnitureResponse)
                .toList();
    }

    public List<LayoutSuggestionResponse> houseSuggestions(Long projectId, String email) {
        projectService.detail(projectId, email);
        List<Room> rooms = roomRepository.findByProjectIdOrderByIdAsc(projectId);
        List<LayoutSuggestionResponse> suggestions = new ArrayList<>();
        boolean hasKitchen = rooms.stream().anyMatch(room -> room.getType().toLowerCase(Locale.ROOT).contains("kitchen"));
        boolean hasDining = rooms.stream().anyMatch(room -> room.getType().toLowerCase(Locale.ROOT).contains("dining"));
        if (hasKitchen && !hasDining) {
            suggestions.add(new LayoutSuggestionResponse("Add a dining zone near the kitchen for better house-level flow.", "suggestion", List.of()));
        }
        long crowdedRooms = rooms.stream()
                .filter(room -> score(room, furnitureItemRepository.findByRoomIdOrderByIdAsc(room.getId())).breakdown().safety() < 70)
                .count();
        if (crowdedRooms > 1) {
            suggestions.add(new LayoutSuggestionResponse("Multiple rooms have movement-flow risks. Reduce furniture density across the plan.", "warning", List.of()));
        }
        long unmappedRooms = rooms.stream().filter(room -> room.getMapX() == null || room.getMapY() == null).count();
        if (unmappedRooms > 0) {
            suggestions.add(new LayoutSuggestionResponse("Map all rooms to improve cross-room circulation checks.", "improve", List.of()));
        }
        return suggestions;
    }

    private RoomLayoutScoreResponse score(Room room, List<FurnitureItem> furniture) {
        double occupiedPercent = furniture.stream()
                .mapToDouble(item -> item.getWidthPercent() * item.getHeightPercent())
                .sum() / 100.0;
        double unusedSpacePercent = clamp(100.0 - occupiedPercent, 0, 100);

        List<LayoutSuggestionResponse> suggestions = new ArrayList<>();
        Grid grid = buildGrid(furniture);
        PathResult path = findPath(grid);
        double overlapPenalty = overlapPenalty(furniture, suggestions);
        double spacingAccuracy = spacingAccuracy(furniture, suggestions);
        double movementFlow = movementFlowScore(path, suggestions);
        double spacingScore = clamp((spacingAccuracy * 0.7) + (movementFlow * 0.3) - overlapPenalty, 0, 100);
        double alignmentScore = alignmentScore(furniture, suggestions);
        double safetyScore = safetyScore(room, furniture, occupiedPercent, overlapPenalty, path, suggestions);
        double spaceScore = spaceScore(room, occupiedPercent, unusedSpacePercent, furniture.size(), suggestions);
        double overall = round((spaceScore * 0.2) + (spacingScore * 0.25) + (alignmentScore * 0.15) + (safetyScore * 0.3) + (movementFlow * 0.1));

        return new RoomLayoutScoreResponse(
                room.getId(),
                overall,
                new LayoutScoreBreakdown(round(spaceScore), round(spacingScore), round(alignmentScore), round(safetyScore)),
                round(unusedSpacePercent),
                suggestions.stream().distinct().limit(8).toList());
    }

    private Grid buildGrid(List<FurnitureItem> furniture) {
        boolean[][] occupied = new boolean[GRID_SIZE][GRID_SIZE];
        for (FurnitureItem item : furniture) {
            int left = clampIndex(percentToGrid(item.getXPercent()));
            int top = clampIndex(percentToGrid(item.getYPercent()));
            int right = clampIndex((int) Math.ceil(((item.getXPercent() + item.getWidthPercent()) / 100.0) * GRID_SIZE) - 1);
            int bottom = clampIndex((int) Math.ceil(((item.getYPercent() + item.getHeightPercent()) / 100.0) * GRID_SIZE) - 1);
            for (int y = top; y <= bottom; y++) {
                for (int x = left; x <= right; x++) {
                    occupied[y][x] = true;
                }
            }
        }
        return new Grid(occupied);
    }

    private PathResult findPath(Grid grid) {
        Cell start = new Cell(GRID_SIZE / 2, GRID_SIZE / 2);
        if (grid.occupied(start)) {
            start = nearestFree(grid, start);
            if (start == null) {
                return new PathResult(false, 0, List.of());
            }
        }
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(node -> node.priority));
        Map<Cell, Cell> cameFrom = new HashMap<>();
        Map<Cell, Integer> cost = new HashMap<>();
        Set<Cell> closed = new HashSet<>();
        open.add(new Node(start, 0, distanceToBoundary(start)));
        cost.put(start, 0);

        while (!open.isEmpty()) {
            Node current = open.poll();
            if (!closed.add(current.cell)) {
                continue;
            }
            if (isBoundary(current.cell)) {
                return new PathResult(true, current.cost, reconstruct(cameFrom, current.cell));
            }
            for (Cell next : neighbors(current.cell)) {
                if (grid.occupied(next)) {
                    continue;
                }
                int nextCost = current.cost + 1;
                if (nextCost < cost.getOrDefault(next, Integer.MAX_VALUE)) {
                    cost.put(next, nextCost);
                    cameFrom.put(next, current.cell);
                    open.add(new Node(next, nextCost, nextCost + distanceToBoundary(next)));
                }
            }
        }
        return new PathResult(false, 0, List.of());
    }

    private Cell nearestFree(Grid grid, Cell start) {
        ArrayDeque<Cell> queue = new ArrayDeque<>();
        Set<Cell> visited = new HashSet<>();
        queue.add(start);
        visited.add(start);
        while (!queue.isEmpty()) {
            Cell current = queue.removeFirst();
            if (!grid.occupied(current)) {
                return current;
            }
            for (Cell next : neighbors(current)) {
                if (visited.add(next)) {
                    queue.add(next);
                }
            }
        }
        return null;
    }

    private List<Cell> reconstruct(Map<Cell, Cell> cameFrom, Cell end) {
        List<Cell> path = new ArrayList<>();
        Cell current = end;
        path.add(current);
        while (cameFrom.containsKey(current)) {
            current = cameFrom.get(current);
            path.add(current);
        }
        return path;
    }

    private double spaceScore(Room room, double occupiedPercent, double unusedSpacePercent, int furnitureCount, List<LayoutSuggestionResponse> suggestions) {
        double roomArea = room.getLength() * room.getWidth();
        if (furnitureCount == 0) {
            suggestions.add(new LayoutSuggestionResponse("Add furniture to start evaluating this room layout.", "suggestion", List.of()));
            return 65;
        }
        double idealOccupied = roomArea < 100 ? 24 : roomArea > 220 ? 38 : 32;
        double score = 100 - Math.abs(occupiedPercent - idealOccupied) * 2.1;
        if (unusedSpacePercent > 78 && roomArea > 120) {
            suggestions.add(new LayoutSuggestionResponse("Add a small table or accent chair to use open space more intentionally.", "suggestion", List.of()));
        }
        if (occupiedPercent > 52 || (roomArea < 100 && furnitureCount > 3)) {
            suggestions.add(new LayoutSuggestionResponse("Remove or shrink one furniture item to reduce crowding.", "warning", List.of()));
            score -= 22;
        }
        return clamp(score, 0, 100);
    }

    /** Candidate layouts from the optimizer contain unsaved items with null ids. */
    private List<Long> idsOf(FurnitureItem... items) {
        return Arrays.stream(items)
                .map(FurnitureItem::getId)
                .filter(Objects::nonNull)
                .toList();
    }

    private double spacingAccuracy(List<FurnitureItem> furniture, List<LayoutSuggestionResponse> suggestions) {
        if (furniture.size() < 2) {
            return 82;
        }
        double score = 100;
        for (int i = 0; i < furniture.size(); i++) {
            for (int j = i + 1; j < furniture.size(); j++) {
                FurnitureItem first = furniture.get(i);
                FurnitureItem second = furniture.get(j);
                double gap = gapBetween(first, second);
                double ideal = idealSpacing(first, second);
                double delta = Math.abs(gap - ideal);
                if (gap > 0 && gap < ideal * 0.55) {
                    score -= 12;
                    suggestions.add(new LayoutSuggestionResponse("Move " + first.getType() + " and " + second.getType() + " farther apart for human clearance.", "improve", idsOf(first, second)));
                } else if (gap > ideal * 3.0 && relatedPair(first, second)) {
                    score -= 8;
                    suggestions.add(new LayoutSuggestionResponse("Reduce the gap between " + first.getType() + " and " + second.getType() + " to improve usability.", "improve", idsOf(first, second)));
                } else {
                    score -= Math.min(8, delta * 0.15);
                }
            }
        }
        return clamp(score, 0, 100);
    }

    private double movementFlowScore(PathResult path, List<LayoutSuggestionResponse> suggestions) {
        if (!path.valid) {
            suggestions.add(new LayoutSuggestionResponse("Move furniture to open a clear center-to-exit path.", "warning", List.of()));
            return 10;
        }
        double direct = GRID_SIZE / 2.0;
        double efficiency = clamp((direct / Math.max(path.length, 1)) * 100, 0, 100);
        if (efficiency < 55) {
            suggestions.add(new LayoutSuggestionResponse("Reposition furniture to make the walking path more direct.", "improve", List.of()));
        }
        return efficiency;
    }

    private double overlapPenalty(List<FurnitureItem> furniture, List<LayoutSuggestionResponse> suggestions) {
        double penalty = 0;
        for (int i = 0; i < furniture.size(); i++) {
            for (int j = i + 1; j < furniture.size(); j++) {
                FurnitureItem first = furniture.get(i);
                FurnitureItem second = furniture.get(j);
                double overlap = overlapRatio(first, second);
                if (overlap > OVERLAP_WARNING_THRESHOLD) {
                    penalty += 30 + overlap * 40;
                    suggestions.add(new LayoutSuggestionResponse("Move or remove overlapping " + first.getType() + " and " + second.getType() + ".", "warning", idsOf(first, second)));
                }
            }
        }
        return penalty;
    }

    private double alignmentScore(List<FurnitureItem> furniture, List<LayoutSuggestionResponse> suggestions) {
        if (furniture.isEmpty()) {
            return 70;
        }
        long aligned = furniture.stream().filter(this::nearWall).count();
        double score = (aligned / (double) furniture.size()) * 100;
        furniture.stream()
                .filter(item -> !nearWall(item))
                .limit(2)
                .forEach(item -> suggestions.add(new LayoutSuggestionResponse("Move " + item.getType() + " closer to a wall for a cleaner layout.", "improve", idsOf(item))));
        furniture.stream()
                .filter(item -> item.getWidthPercent() > item.getHeightPercent() * 1.8 && !nearWall(item))
                .limit(1)
                .forEach(item -> suggestions.add(new LayoutSuggestionResponse("Rotate " + item.getType() + " or align it with a wall to improve flow.", "improve", idsOf(item))));
        return clamp(score, 20, 100);
    }

    private double safetyScore(Room room, List<FurnitureItem> furniture, double occupiedPercent, double overlapPenalty, PathResult path, List<LayoutSuggestionResponse> suggestions) {
        double score = path.valid ? 100 : 45;
        if (!path.valid) {
            suggestions.add(new LayoutSuggestionResponse("Exit path is blocked. Move furniture out of the center route.", "warning", furniture.stream().map(FurnitureItem::getId).toList()));
        }
        if (occupiedPercent > 52 || (room.getLength() * room.getWidth() < 100 && furniture.size() > 3)) {
            score -= 25;
            suggestions.add(new LayoutSuggestionResponse("Remove one item to prevent overcrowding in this room.", "warning", furniture.stream().map(FurnitureItem::getId).toList()));
        }
        score -= Math.min(35, overlapPenalty * 0.45);
        return clamp(score, 0, 100);
    }

    private List<List<FurnitureItem>> optimizerCandidates(Room room, List<FurnitureItem> current) {
        List<String> types = current.isEmpty() ? defaultTypes(room) : current.stream().map(FurnitureItem::getType).distinct().toList();
        List<List<FurnitureItem>> candidates = new ArrayList<>();
        candidates.add(current.stream().map(item -> cloneItem(item, item.getXPercent(), item.getYPercent(), item.getWidthPercent(), item.getHeightPercent(), item.getRotationAngle())).toList());
        candidates.add(candidate(types, List.of(6.0, 58.0, 36.0, 72.0), List.of(8.0, 12.0, 38.0, 56.0)));
        candidates.add(candidate(types, List.of(8.0, 64.0, 36.0, 70.0), List.of(58.0, 8.0, 38.0, 58.0)));
        candidates.add(candidate(types, List.of(12.0, 56.0, 38.0, 72.0), List.of(12.0, 56.0, 38.0, 72.0)));
        return candidates;
    }

    private List<FurnitureItem> candidate(List<String> types, List<Double> xs, List<Double> ys) {
        List<FurnitureItem> items = new ArrayList<>();
        for (int i = 0; i < types.size(); i++) {
            String type = types.get(i);
            double width = defaultWidth(type);
            double height = defaultHeight(type);
            items.add(item(type, xs.get(i % xs.size()), ys.get(i % ys.size()), width, height, 0));
        }
        return items;
    }

    private List<String> defaultTypes(Room room) {
        String type = room.getType().toLowerCase(Locale.ROOT);
        if (type.contains("bedroom")) return List.of("Bed", "Wardrobe", "Table");
        if (type.contains("living")) return List.of("Sofa", "TV unit", "Table");
        if (type.contains("dining")) return List.of("Table", "Sofa");
        if (type.contains("kitchen")) return List.of("Wardrobe", "Table");
        return List.of("Table");
    }

    private double idealSpacing(FurnitureItem first, FurnitureItem second) {
        if (relatedPair(first, second)) {
            return 10;
        }
        if (first.getType().toLowerCase(Locale.ROOT).contains("bed") || second.getType().toLowerCase(Locale.ROOT).contains("bed")) {
            return 8;
        }
        return 6;
    }

    private boolean relatedPair(FurnitureItem first, FurnitureItem second) {
        String pair = (first.getType() + " " + second.getType()).toLowerCase(Locale.ROOT);
        return pair.contains("sofa") && pair.contains("tv") || pair.contains("bed") && pair.contains("table");
    }

    private boolean nearWall(FurnitureItem item) {
        return item.getXPercent() <= WALL_ALIGNMENT_THRESHOLD
                || item.getYPercent() <= WALL_ALIGNMENT_THRESHOLD
                || item.getXPercent() + item.getWidthPercent() >= 100 - WALL_ALIGNMENT_THRESHOLD
                || item.getYPercent() + item.getHeightPercent() >= 100 - WALL_ALIGNMENT_THRESHOLD;
    }

    private double gapBetween(FurnitureItem first, FurnitureItem second) {
        double horizontalGap = Math.max(0, Math.max(first.getXPercent(), second.getXPercent()) - Math.min(first.getXPercent() + first.getWidthPercent(), second.getXPercent() + second.getWidthPercent()));
        double verticalGap = Math.max(0, Math.max(first.getYPercent(), second.getYPercent()) - Math.min(first.getYPercent() + first.getHeightPercent(), second.getYPercent() + second.getHeightPercent()));
        return Math.sqrt(horizontalGap * horizontalGap + verticalGap * verticalGap);
    }

    private double overlapRatio(FurnitureItem first, FurnitureItem second) {
        double overlapWidth = Math.max(0, Math.min(first.getXPercent() + first.getWidthPercent(), second.getXPercent() + second.getWidthPercent()) - Math.max(first.getXPercent(), second.getXPercent()));
        double overlapHeight = Math.max(0, Math.min(first.getYPercent() + first.getHeightPercent(), second.getYPercent() + second.getHeightPercent()) - Math.max(first.getYPercent(), second.getYPercent()));
        double overlap = overlapWidth * overlapHeight;
        double smaller = Math.min(first.getWidthPercent() * first.getHeightPercent(), second.getWidthPercent() * second.getHeightPercent());
        return smaller == 0 ? 0 : overlap / smaller;
    }

    private Room ownedRoom(Long projectId, Long roomId) {
        return roomRepository.findById(roomId)
                .filter(existing -> existing.getProject().getId().equals(projectId))
                .orElseThrow(() -> new ApiNotFoundException("Room not found"));
    }

    private FurnitureItem cloneForRoom(FurnitureItem source, Room room) {
        FurnitureItem item = cloneItem(source, source.getXPercent(), source.getYPercent(), source.getWidthPercent(), source.getHeightPercent(), source.getRotationAngle());
        item.setRoom(room);
        return item;
    }

    private FurnitureItem cloneItem(FurnitureItem source, double x, double y, double width, double height, double rotation) {
        return item(source.getType(), x, y, width, height, rotation);
    }

    private FurnitureItem item(String type, double x, double y, double width, double height, double rotation) {
        FurnitureItem item = new FurnitureItem();
        item.setType(type);
        item.setXPercent(clamp(x, 0, 100 - width));
        item.setYPercent(clamp(y, 0, 100 - height));
        item.setWidthPercent(width);
        item.setHeightPercent(height);
        item.setRotationAngle(rotation);
        return item;
    }

    private FurnitureResponse toFurnitureResponse(FurnitureItem furniture) {
        return new FurnitureResponse(furniture.getId(), furniture.getType(), furniture.getXPercent(), furniture.getYPercent(), furniture.getWidthPercent(), furniture.getHeightPercent(), furniture.getRotationAngle());
    }

    private List<Cell> neighbors(Cell cell) {
        List<Cell> cells = new ArrayList<>(4);
        if (cell.x > 0) cells.add(new Cell(cell.x - 1, cell.y));
        if (cell.x < GRID_SIZE - 1) cells.add(new Cell(cell.x + 1, cell.y));
        if (cell.y > 0) cells.add(new Cell(cell.x, cell.y - 1));
        if (cell.y < GRID_SIZE - 1) cells.add(new Cell(cell.x, cell.y + 1));
        return cells;
    }

    private boolean isBoundary(Cell cell) {
        return cell.x == 0 || cell.y == 0 || cell.x == GRID_SIZE - 1 || cell.y == GRID_SIZE - 1;
    }

    private int distanceToBoundary(Cell cell) {
        return Math.min(Math.min(cell.x, cell.y), Math.min(GRID_SIZE - 1 - cell.x, GRID_SIZE - 1 - cell.y));
    }

    private int percentToGrid(double percent) {
        return (int) Math.floor((percent / 100.0) * GRID_SIZE);
    }

    private int clampIndex(int value) {
        return Math.min(GRID_SIZE - 1, Math.max(0, value));
    }

    private double defaultWidth(String type) {
        String key = type.toLowerCase(Locale.ROOT);
        if (key.contains("bed") || key.contains("sofa")) return 30;
        if (key.contains("wardrobe")) return 18;
        if (key.contains("tv")) return 26;
        return 20;
    }

    private double defaultHeight(String type) {
        String key = type.toLowerCase(Locale.ROOT);
        if (key.contains("wardrobe")) return 34;
        if (key.contains("tv")) return 12;
        if (key.contains("bed") || key.contains("sofa")) return 22;
        return 18;
    }

    private double clamp(double value, double min, double max) {
        return Math.min(max, Math.max(min, value));
    }

    private double round(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private record Grid(boolean[][] occupied) {
        boolean occupied(Cell cell) {
            return occupied[cell.y][cell.x];
        }
    }

    private record Cell(int x, int y) {}

    private record Node(Cell cell, int cost, double priority) {}

    private record PathResult(boolean valid, int length, List<Cell> path) {}
}
