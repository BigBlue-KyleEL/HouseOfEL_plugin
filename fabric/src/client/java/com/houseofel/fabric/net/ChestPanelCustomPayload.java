package com.houseofel.fabric.net;

import com.houseofel.common.net.ChestPanelPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record ChestPanelCustomPayload(ChestPanelPayload inner) implements CustomPacketPayload {

    public static final Type<ChestPanelCustomPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("houseofel", "chest_panel"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChestPanelCustomPayload> CODEC =
            new StreamCodec<>() {
                @Override
                public ChestPanelCustomPayload decode(RegistryFriendlyByteBuf buf) {
                    byte[] bytes = new byte[buf.readableBytes()];
                    buf.readBytes(bytes);
                    return new ChestPanelCustomPayload(ChestPanelPayload.fromBytes(bytes));
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, ChestPanelCustomPayload value) {
                    buf.writeBytes(value.inner().toBytes());
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
