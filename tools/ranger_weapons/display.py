"""Item model display transforms of the ranger's weapons, worked out from each model's own extent.

The game draws a ``builtin/entity`` item with ``GeoItemRenderer``: the model's file origin (the main grip) at the
bottom middle of the item's block, the file's x and y as they are and its z turned over, so the barrel (file -z)
points to the block's +z. Vanilla then applies the display transform as ``T + R * S * (p - 0.5)`` (``R`` from the
Euler angles as JOML's ``rotationXYZ``; the left hand mirrors x of ``T`` and the y and z angles).

What each place needs (worked out in the frames vanilla sets up):

* ``thirdperson_*``: the hand's item frame has +y pointing up and -z along the arm when the arm is raised to aim,
  +x outwards; a turn of 180 degrees about y lays the barrel along the arm with the weapon's right side out, and
  the translation puts the grip in the fist;
* ``firstperson_*``: the camera's frame (+x right, +y up, -z ahead), so the same turn points the barrel ahead,
  nudged a few degrees towards the crosshair;
* ``gui``: the slot looks at the block from +z; the weapon is turned to point right and tilted up (long weapons
  more, so they fill the slot along its diagonal), its top tipped a little towards the viewer, scaled to fill the
  slot and centred;
* ``fixed`` (item frames): the same picture seen from the frame's side (-z), flat against it;
* ``ground``: level, centred and small.
"""

from __future__ import annotations

import math

import numpy as np

from tools.summoner_armor.geometry import Model

#: How the inventory icon is turned per category: (tilt up of the barrel, degrees; how much of the slot it fills).
GUI_POSE = {"BOW": (45.0, 0.98), "CROSSBOW": (32.0, 0.98), "PISTOL": (14.0, 0.9), "RIFLE": (38.0, 1.04),
            "SNIPER": (40.0, 1.08)}
#: Size in the hands: model pixels to the player's pixels.
HAND_SCALE = {"BOW": 0.62, "CROSSBOW": 0.66, "PISTOL": 0.85, "RIFLE": 0.64, "SNIPER": 0.56}
FIRST_PERSON_SCALE = {"BOW": 0.62, "CROSSBOW": 0.6, "PISTOL": 0.75, "RIFLE": 0.56, "SNIPER": 0.5}
#: Where the grip sits in the fist, relative to vanilla's hand point (pixels of the item frame): down onto the
#: arm's axis and a pixel further down the arm.
FIST = (0.0, -2.0, -1.0)
GUI_TIP = 18.0
FIRST_PERSON_YAW = 5.0


def _rx(degrees: float) -> np.ndarray:
    c, s = math.cos(math.radians(degrees)), math.sin(math.radians(degrees))
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]], dtype=np.float64)


def _ry(degrees: float) -> np.ndarray:
    c, s = math.cos(math.radians(degrees)), math.sin(math.radians(degrees))
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]], dtype=np.float64)


def _rz(degrees: float) -> np.ndarray:
    c, s = math.cos(math.radians(degrees)), math.sin(math.radians(degrees))
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]], dtype=np.float64)


def file_rotation(rotation: tuple[float, float, float]) -> np.ndarray:
    """The matrix of a Bedrock rotation (degrees) in file space: the game turns Z, then Y, then X in its y-down
    model space, which in the file's y-up space is the same turns with every angle negated."""
    x, y, z = rotation
    return _rz(-z) @ _ry(-y) @ _rx(-x)


def model_points(model: Model) -> np.ndarray:
    """Every cube corner of the model at rest, file space (pixels), shape (n, 3)."""
    transforms: dict[str, np.ndarray] = {}
    points = []
    for bone in model.bones:
        local = np.eye(4)
        pivot = np.array(bone.pivot, dtype=np.float64)
        turn = np.eye(4)
        turn[:3, :3] = file_rotation(bone.rotation)
        to_pivot, back = np.eye(4), np.eye(4)
        to_pivot[:3, 3] = pivot
        back[:3, 3] = -pivot
        local = to_pivot @ turn @ back
        matrix = transforms[bone.parent] @ local if bone.parent is not None else local
        transforms[bone.name] = matrix
        for cube in bone.cubes:
            origin = np.array(cube.origin, dtype=np.float64) - cube.inflate
            size = np.array(cube.size, dtype=np.float64) + 2 * cube.inflate
            corners = np.array([[origin[0] + size[0] * i, origin[1] + size[1] * j, origin[2] + size[2] * k]
                                for i in (0, 1) for j in (0, 1) for k in (0, 1)])
            if cube.rotation is not None:
                centre = np.array(cube.pivot, dtype=np.float64)
                corners = (corners - centre) @ file_rotation(cube.rotation).T + centre
            homogeneous = np.hstack([corners, np.ones((8, 1))])
            points.append((homogeneous @ matrix.T)[:, :3])
    if not points:
        raise ValueError(f"{model.name} has no cubes")
    return np.vstack(points)


def block_space(points: np.ndarray) -> np.ndarray:
    """File-space points (pixels) relative to the item block's centre, blocks: ``p - 0.5`` of the display maths."""
    return np.column_stack([points[:, 0] / 16.0, points[:, 1] / 16.0 - 0.5, -points[:, 2] / 16.0])


def euler_xyz(matrix: np.ndarray) -> tuple[float, float, float]:
    """Angles (degrees) ``(a, b, c)`` with ``Rx(a) Ry(b) Rz(c) = matrix`` (JOML's ``rotationXYZ``)."""
    b = math.asin(max(-1.0, min(1.0, matrix[0, 2])))
    if abs(math.cos(b)) > 1e-6:
        a = math.atan2(-matrix[1, 2], matrix[2, 2])
        c = math.atan2(-matrix[0, 1], matrix[0, 0])
    else:
        a = math.atan2(matrix[2, 1], matrix[1, 1])
        c = 0.0
    return tuple(round(math.degrees(v), 3) + 0.0 for v in (a, b, c))


def euler_matrix(angles: tuple[float, float, float]) -> np.ndarray:
    """The rotation vanilla builds from display angles (degrees)."""
    return _rx(angles[0]) @ _ry(angles[1]) @ _rz(angles[2])


def _entry(rotation: np.ndarray, translation: np.ndarray, scale: float) -> dict:
    """A display entry; translation in the file's units (sixteenths of a block)."""
    if scale > 4.0:
        raise ValueError(f"display scale {scale} is above vanilla's limit of 4")
    pixels = translation * 16.0
    if np.any(np.abs(pixels) > 80.0):
        raise ValueError(f"display translation {pixels} is beyond vanilla's limit of 80")
    return {"rotation": list(euler_xyz(rotation)), "translation": [round(float(v), 3) + 0.0 for v in pixels],
            "scale": [round(scale, 4)] * 3}


def _fitted(points: np.ndarray, rotation: np.ndarray, fill: float) -> tuple[np.ndarray, float]:
    """The scale that makes the turned points ``fill`` blocks across at most, and the translation that centres
    them (blocks)."""
    turned = points @ rotation.T
    low, high = turned.min(axis=0), turned.max(axis=0)
    extent = max(high[0] - low[0], high[1] - low[1])
    if extent <= 0.0:
        raise ValueError("a model with no extent cannot be fitted")
    scale = fill / extent
    return -(low + high) / 2.0 * scale, scale


def display(model: Model, category: str) -> dict:
    """The ``display`` section of a weapon's item model.

    :raises KeyError: for an unknown category
    """
    points = block_space(model_points(model))
    tilt, fill = GUI_POSE[category]
    gui_rotation = _rx(GUI_TIP) @ _rz(tilt) @ _ry(90.0)
    gui_translation, gui_scale = _fitted(points, gui_rotation, fill)
    fixed_rotation = _ry(180.0) @ _rz(tilt) @ _ry(90.0)
    fixed_translation, fixed_scale = _fitted(points, fixed_rotation, fill * 0.95)
    ground_rotation = _ry(90.0)
    ground_translation, ground_scale = _fitted(points, ground_rotation, 0.62)
    hand = HAND_SCALE[category]
    hand_rotation = _ry(180.0)
    # The grip (file origin, block-space (0, -0.5, 0)) lands on vanilla's hand point, then moves into the fist.
    hand_translation = np.array([0.0, 0.5 * hand, 0.0]) + np.array(FIST) / 16.0
    first = FIRST_PERSON_SCALE[category]
    first_rotation = _ry(180.0 + FIRST_PERSON_YAW)
    first_translation = np.array([0.0, 0.5 * first, 0.0])
    third = _entry(hand_rotation, hand_translation, hand)
    first_entry = _entry(first_rotation, first_translation, first)
    return {
        "thirdperson_righthand": third,
        "thirdperson_lefthand": third,
        "firstperson_righthand": first_entry,
        "firstperson_lefthand": first_entry,
        "gui": _entry(gui_rotation, gui_translation, gui_scale),
        "ground": _entry(ground_rotation, ground_translation, ground_scale),
        "fixed": _entry(fixed_rotation, fixed_translation, fixed_scale),
    }


def item_model(weapon_id: str, model: Model, category: str) -> dict:
    """A weapon's item model JSON: drawn in code (``builtin/entity``), its texture as the break particle."""
    return {
        "parent": "minecraft:builtin/entity",
        "gui_light": "front",
        "textures": {"particle": f"bubblegun:item/ranger/{weapon_id}"},
        "display": display(model, category),
    }


def apply(entry: dict, points: np.ndarray, left_handed: bool = False) -> np.ndarray:
    """Block-space points (blocks, relative to the block centre) placed by a display entry, as vanilla does:
    ``T + R * S * p``. For checking the transforms in previews and tests."""
    angles = list(entry["rotation"])
    translation = np.array(entry["translation"], dtype=np.float64) / 16.0
    if left_handed:
        angles[1], angles[2] = -angles[1], -angles[2]
        translation[0] = -translation[0]
    rotation = euler_matrix(tuple(angles))
    scale = np.array(entry["scale"], dtype=np.float64)
    return (points * scale) @ rotation.T + translation
