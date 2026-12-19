package com.ganhaoton.lucine.client;

import com.ganhaoton.lucine.Debug;
import com.ganhaoton.lucine.Lucine;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * 隐藏功能：玩家名为 ganhaoton 时，在任意物品栏界面（含创造模式全部标签页）
 * 对着物品按 Ctrl+C，把该物品的 ID（如 minecraft:apple）复制到系统剪贴板。不写入 README。
 */
@EventBusSubscriber(modid = Lucine.MODID, value = Dist.CLIENT)
public final class CopyItemIdHandler {
    private CopyItemIdHandler() {
    }

    private static final String TARGET_PLAYER = "ganhaoton";

    @SubscribeEvent
    public static void onKeyPressed(ScreenEvent.KeyPressed.Post event) {
        if (event.getKeyCode() != InputConstants.KEY_C) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (!TARGET_PLAYER.equals(mc.player.getGameProfile().getName())) return;
        // AbstractContainerScreen 覆盖生存背包、创造物品栏（含各标签页）、箱子等全部容器界面
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) return;

        var window = mc.getWindow();
        boolean ctrl = window != null && (InputConstants.isKeyDown(window.getWindow(), InputConstants.KEY_LCONTROL)
                || InputConstants.isKeyDown(window.getWindow(), InputConstants.KEY_RCONTROL));
        if (!ctrl) return;

        // getSlotUnderMouse() 是 public，不依赖反射字段；创造模式屏幕同样在每次渲染时更新它
        Slot slot = screen.getSlotUnderMouse();
        if (slot == null || !slot.hasItem()) {
            Debug.log("COPY", "无悬停物品 screen={}", screen.getClass().getSimpleName());
            return;
        }
        ItemStack stack = slot.getItem();
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        mc.keyboardHandler.setClipboard(id);
        Debug.log("COPY", "已复制 id={} screen={}", id, screen.getClass().getSimpleName());
    }
}
