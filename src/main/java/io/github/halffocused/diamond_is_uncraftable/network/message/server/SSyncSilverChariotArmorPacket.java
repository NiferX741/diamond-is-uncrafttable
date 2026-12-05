package io.github.halffocused.diamond_is_uncraftable.network.message.server;

import io.github.halffocused.diamond_is_uncraftable.entity.stand.SilverChariotEntity;
import io.github.halffocused.diamond_is_uncraftable.network.message.IMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SSyncSilverChariotArmorPacket implements IMessage<SSyncSilverChariotArmorPacket> {
    private int standID;
    private boolean hasArmor;

    public SSyncSilverChariotArmorPacket() {
    }

    public SSyncSilverChariotArmorPacket(int standID, boolean hasArmor) {
        this.standID = standID;
        this.hasArmor = hasArmor;
    }

    @Override
    public SSyncSilverChariotArmorPacket decode(FriendlyByteBuf buffer) {
        return new SSyncSilverChariotArmorPacket(buffer.readInt(), buffer.readBoolean());
    }

    @Override
    public void handle(SSyncSilverChariotArmorPacket message, Supplier<NetworkEvent.Context> ctx) {
        if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_CLIENT) {
            ctx.get().enqueueWork(() -> {
                if (Minecraft.getInstance().level == null) return;
                Entity entity = Minecraft.getInstance().level.getEntity(message.standID);
                if (entity != null)
                    if (entity instanceof SilverChariotEntity)
                        ((SilverChariotEntity) entity).putHasArmor(message.hasArmor);
            });
        }
        ctx.get().setPacketHandled(true);
    }

    @Override
    public void encode(SSyncSilverChariotArmorPacket message, FriendlyByteBuf buffer) {
        buffer.writeInt(message.standID);
        buffer.writeBoolean(message.hasArmor);
    }
}
