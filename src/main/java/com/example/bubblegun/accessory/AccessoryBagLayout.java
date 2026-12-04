package com.example.bubblegun.accessory;

/**
 * Where everything sits in the accessory bag window, in GUI pixels from its top left corner. Shared by the
 * screen handler (slot positions) and the screen (drawing). Slot positions are the top left of the 16x16 item.
 */
public final class AccessoryBagLayout {

    public static final int WIDTH = 344;
    public static final int HEIGHT = 238;
    public static final int SLOT_SIZE = 18;
    /** Room around panels. */
    public static final int MARGIN = 6;

    /** Header with the title; the rainbow divider runs under it. */
    public static final int DIVIDER_Y = 19;

    /** Equipment panel on the left: two columns of four slots around the player figure. */
    public static final int EQUIPMENT_PANEL_X = MARGIN;
    public static final int EQUIPMENT_PANEL_Y = 24;
    public static final int EQUIPMENT_PANEL_WIDTH = 90;
    public static final int EQUIPMENT_PANEL_HEIGHT = 112;
    public static final int EQUIPMENT_LEFT_X = EQUIPMENT_PANEL_X + 6;
    public static final int EQUIPMENT_RIGHT_X = EQUIPMENT_PANEL_X + EQUIPMENT_PANEL_WIDTH - 6 - 16;
    public static final int EQUIPMENT_TOP_Y = EQUIPMENT_PANEL_Y + 16;
    public static final int EQUIPMENT_STEP = 23;
    public static final int EQUIPMENT_PER_COLUMN = 4;

    /** Storage grid: 6x6 slots in the middle. */
    public static final int GRID_COLUMNS = 6;
    public static final int GRID_ROWS = 6;
    public static final int GRID_PANEL_X = EQUIPMENT_PANEL_X + EQUIPMENT_PANEL_WIDTH + 4;
    public static final int GRID_PANEL_Y = EQUIPMENT_PANEL_Y;
    public static final int GRID_PANEL_WIDTH = GRID_COLUMNS * SLOT_SIZE + 8;
    public static final int GRID_PANEL_HEIGHT = EQUIPMENT_PANEL_HEIGHT;
    public static final int GRID_X = GRID_PANEL_X + 5;
    public static final int GRID_Y = GRID_PANEL_Y + (GRID_PANEL_HEIGHT - GRID_ROWS * SLOT_SIZE) / 2 + 1;

    /** Item info panel on the right, full height. */
    public static final int INFO_X = GRID_PANEL_X + GRID_PANEL_WIDTH + 4;
    public static final int INFO_Y = EQUIPMENT_PANEL_Y;
    public static final int INFO_WIDTH = WIDTH - MARGIN - INFO_X;
    public static final int INFO_HEIGHT = 202;

    /** Player inventory under the equipment and storage panels. */
    public static final int PLAYER_LABEL_Y = EQUIPMENT_PANEL_Y + EQUIPMENT_PANEL_HEIGHT + 4;
    public static final int PLAYER_INVENTORY_X = MARGIN + (INFO_X - 4 - MARGIN - 9 * SLOT_SIZE) / 2 + 1;
    public static final int PLAYER_INVENTORY_Y = PLAYER_LABEL_Y + 11;
    public static final int HOTBAR_Y = PLAYER_INVENTORY_Y + 3 * SLOT_SIZE + 4;

    /** Control hints along the bottom. */
    public static final int HINTS_Y = HEIGHT - 11;

    private AccessoryBagLayout() {
    }

    /** X of equipment slot {@code index} (0..7): the first four on the left, the rest on the right. */
    public static int equipmentX(int index) {
        return index < EQUIPMENT_PER_COLUMN ? EQUIPMENT_LEFT_X : EQUIPMENT_RIGHT_X;
    }

    /** Y of equipment slot {@code index} (0..7). */
    public static int equipmentY(int index) {
        return EQUIPMENT_TOP_Y + (index % EQUIPMENT_PER_COLUMN) * EQUIPMENT_STEP;
    }
}
