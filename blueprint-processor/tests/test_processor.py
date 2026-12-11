"""Tests for the OpenCV blueprint processor: geometry helpers and the HTTP endpoint."""
import cv2
import numpy as np
import pytest
from fastapi.testclient import TestClient

from app.main import app, detection_confidence, merge_nearby_lines, overlaps_existing

client = TestClient(app)


def png_bytes(image: np.ndarray) -> bytes:
    ok, encoded = cv2.imencode(".png", image)
    assert ok
    return encoded.tobytes()


def synthetic_floor_plan() -> np.ndarray:
    """White sheet with two rectangular rooms drawn as thick dark walls."""
    image = np.full((600, 800, 3), 255, dtype=np.uint8)
    cv2.rectangle(image, (60, 60), (360, 300), (0, 0, 0), 6)
    cv2.rectangle(image, (420, 80), (740, 520), (0, 0, 0), 6)
    return image


def test_merge_nearby_lines_handles_no_lines():
    assert merge_nearby_lines(None) == []


def test_merge_nearby_lines_merges_parallel_walls_and_keeps_distant_ones():
    lines = np.array([
        [[0, 100, 200, 100]],    # horizontal
        [[150, 105, 400, 105]],  # horizontal, 5px away: same wall
        [[0, 300, 400, 300]],    # horizontal, far away: separate wall
        [[50, 0, 50, 250]],      # vertical
    ])
    merged = merge_nearby_lines(lines)

    horizontals = [line for line in merged if line[1] == line[3]]
    verticals = [line for line in merged if line[0] == line[2]]
    assert len(horizontals) == 2
    assert len(verticals) == 1
    first = min(horizontals, key=lambda line: line[1])
    assert first[0] == 0 and first[2] == 400  # merged wall spans both segments


@pytest.mark.parametrize("corners, expected_order", [(4, 0), (6, 1), (12, 2)])
def test_detection_confidence_prefers_four_cornered_rooms(corners, expected_order):
    scores = [detection_confidence(20_000, 480_000, 0.9, c) for c in (4, 6, 12)]
    assert scores == sorted(scores, reverse=True)
    assert scores[expected_order] == detection_confidence(20_000, 480_000, 0.9, corners)


def test_detection_confidence_is_bounded():
    assert detection_confidence(0, 1_000_000, 0.0, 20) == pytest.approx(0.35)
    assert detection_confidence(1_000_000, 1_000_000, 1.0, 4) <= 0.98


def test_overlaps_existing_detects_duplicate_boxes():
    accepted = [(0, 0, 100, 100)]
    assert overlaps_existing((10, 10, 80, 80), accepted)
    assert not overlaps_existing((200, 200, 50, 50), accepted)


def test_health():
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json() == {"status": "ok"}


def test_rejects_unsupported_content_type():
    response = client.post("/process-blueprint", files={"file": ("plan.pdf", b"%PDF-1.4", "application/pdf")})
    assert response.status_code == 400


def test_rejects_undecodable_image():
    response = client.post("/process-blueprint", files={"file": ("plan.png", b"not an image", "image/png")})
    assert response.status_code == 400
    assert "decode" in response.json()["detail"]


def test_detects_rooms_in_synthetic_floor_plan():
    response = client.post(
        "/process-blueprint",
        files={"file": ("plan.png", png_bytes(synthetic_floor_plan()), "image/png")},
    )
    assert response.status_code == 200
    detections = response.json()
    assert len(detections) >= 2

    for detection in detections:
        assert 0.35 <= detection["confidence"] <= 0.98
        assert 0 <= detection["xPercent"] <= 100
        assert 0 <= detection["yPercent"] <= 100

    # The larger right-hand room (x ~52-93%, y ~13-87%) should be among the detections.
    assert any(
        45 <= d["xPercent"] <= 60 and 40 <= d["widthPercent"] <= 50 and 60 <= d["heightPercent"] <= 80
        for d in detections
    )
    confidences = [d["confidence"] for d in detections]
    assert confidences == sorted(confidences, reverse=True)
