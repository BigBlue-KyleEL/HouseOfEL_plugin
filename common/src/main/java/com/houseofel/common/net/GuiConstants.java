package com.houseofel.common.net;

public final class GuiConstants {

    public static final int SCHEMA_VERSION = 4;
    /** First schema whose client draws the chest panel ({@link ChestPanelPayload}). */
    public static final int CHEST_PANEL_SCHEMA = 4;

    public static final String HANDSHAKE_CHANNEL = "houseofel:handshake";
    public static final String OPEN_SCREEN_CHANNEL = "houseofel:open_screen";
    public static final String CLOSE_SCREEN_CHANNEL = "houseofel:close_screen";
    public static final String DISPATCH_CHANNEL = "houseofel:dispatch";
    public static final String SCREEN_CLOSED_CHANNEL = "houseofel:screen_closed";
    public static final String CHEST_PANEL_CHANNEL = "houseofel:chest_panel";

    private GuiConstants() {}
}
