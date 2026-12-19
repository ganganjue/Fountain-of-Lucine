package com.ganhaoton.lucine.client;

import com.ganhaoton.lucine.Debug;
import com.ganhaoton.lucine.data.DataManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

import java.util.List;

/** 客户端网络回调。 */
public final class ClientHandler {
    private ClientHandler() {
    }

    public static void openSyncScreen() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.setScreen(new SyncScreen()));
    }

    /** 收到服务器下发的对话列表 ID 列表，按服务器 IP 落盘。 */
    public static void onServerList(List<String> ids) {
        DataManager.INSTANCE.saveServerList(serverKey(), ids);
    }

    /** 收到服务端下发的对话列表文件，写入本地 chatlist（服务端为准）。 */
    public static void onServerChatLists(List<String> names, List<String> contents) {
        int count = DataManager.INSTANCE.applyServerChatLists(names, contents);
        Debug.log("SYNC", "已同步服务端对话列表到本地 {} 个文件，服务器={}", count, serverKey());
    }

    /** 与 Listen to me 一致：按当前服务器 IP 作为 key，本地用 "local"。 */
    public static String serverKey() {
        Minecraft mc = Minecraft.getInstance();
        ServerData data = mc.getCurrentServer();
        return data != null && data.ip != null ? data.ip : "local";
    }
}
