package com.houseofel.weapons.engine;

/**
 * One look/state of a weapon. {@code itemModel} is the Java item_model id; the Bedrock item (Geyser mapping) and
 * the client mod both key off it.
 */
public record WeaponForm(String id, String itemModel) {
}
