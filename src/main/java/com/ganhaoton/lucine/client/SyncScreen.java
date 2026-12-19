package com.ganhaoton.lucine.client;

import com.ganhaoton.lucine.Lucine;
import com.ganhaoton.lucine.data.ChatList;
import com.ganhaoton.lucine.data.DataManager;
import com.ganhaoton.lucine.network.ModPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** 同步页面：列出客户端本地 chatlist 文件，勾选后上传到服务器。 */
public final class SyncScreen extends Screen {
    /** 勾选状态与滚动位置跨重建保留（重建用 minecraft.setScreen）。 */
    private static final Map<String, Boolean> SELECTED = new LinkedHashMap<>();
    private static int scrollOffset;

    public SyncScreen() {
        super(Component.literal("露景泉 - 同步对话列表"));
        try (Stream<Path> stream = Files.list(DataManager.INSTANCE.chatListDir())) {
            stream.filter(p -> p.toString().endsWith(".json")).sorted().forEach(path -> {
                String name = path.getFileName().toString();
                SELECTED.putIfAbsent(name, false);
            });
        } catch (IOException e) {
            Lucine.LOGGER.error("列出本地对话列表失败", e);
        }
    }

    @Override
    protected void init() {
        super.init();
        int top = 44;
        int rowHeight = 22;
        int visible = Math.max(1, (this.height - top - 60) / rowHeight);
        int maxOffset = Math.max(0, SELECTED.size() - visible);
        scrollOffset = Math.min(scrollOffset, maxOffset);

        List<String> names = new ArrayList<>(SELECTED.keySet());
        for (int i = 0; i < visible && scrollOffset + i < names.size(); i++) {
            String name = names.get(scrollOffset + i);
            boolean checked = Boolean.TRUE.equals(SELECTED.get(name));
            String label = (checked ? "[✓] " : "[ ] ") + ChatList.idFromFileName(name);
            this.addRenderableWidget(Button.builder(Component.literal(label), btn -> {
                SELECTED.put(name, !Boolean.TRUE.equals(SELECTED.get(name)));
                rebuild();
            }).bounds(this.width / 2 - 150, top + i * rowHeight, 300, 20).build());
        }
        if (maxOffset > 0) {
            this.addRenderableWidget(Button.builder(Component.literal("▲ 上滚"), btn -> {
                scrollOffset = Math.max(0, scrollOffset - visible / 2);
                rebuild();
            }).bounds(this.width / 2 - 150, top - 20, 60, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal("▼ 下滚"), btn -> {
                scrollOffset = Math.min(maxOffset, scrollOffset + visible / 2);
                rebuild();
            }).bounds(this.width / 2 + 90, top - 20, 60, 18).build());
        }
        this.addRenderableWidget(Button.builder(Component.literal("上传勾选"), btn -> upload())
                .bounds(this.width / 2 - 150, this.height - 44, 145, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("取消"), btn -> this.onClose())
                .bounds(this.width / 2 + 5, this.height - 44, 145, 20).build());
    }

    private void rebuild() {
        Minecraft.getInstance().setScreen(new SyncScreen());
    }

    private void upload() {
        List<String> names = new ArrayList<>();
        List<String> contents = new ArrayList<>();
        for (Map.Entry<String, Boolean> entry : SELECTED.entrySet()) {
            if (!Boolean.TRUE.equals(entry.getValue())) continue;
            Path file = DataManager.INSTANCE.chatListDir().resolve(entry.getKey());
            try {
                names.add(entry.getKey());
                contents.add(Files.readString(file, StandardCharsets.UTF_8));
            } catch (IOException e) {
                Lucine.LOGGER.error("读取待上传文件失败: {}", file, e);
            }
        }
        if (names.isEmpty()) return;
        PacketDistributor.sendToServer(new ModPayloads.UploadPayload(names, contents));
        this.onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(this.font, this.title, this.width / 2, 16, 0xFFFFFF);
        g.drawCenteredString(this.font,
                Component.literal("勾选要上传到服务器的对话列表文件（仅管理员生效）"),
                this.width / 2, 30, 0xAAAAAA);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
