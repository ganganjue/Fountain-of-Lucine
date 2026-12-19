package com.ganhaoton.lucine.network;

import com.ganhaoton.lucine.Debug;
import com.ganhaoton.lucine.Lucine;
import com.ganhaoton.lucine.client.ClientHandler;
import com.ganhaoton.lucine.data.DataManager;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 网络载荷：内容统一用 UTF-8 字符串/字符串数组承载，编解码简单可靠。 */
public final class ModPayloads {
    private ModPayloads() {
    }

    private static final int MAX_JSON = 4_000_000;

    private static StreamCodec<RegistryFriendlyByteBuf, String> stringCodec() {
        return new StreamCodec<>() {
            @Override
            public String decode(RegistryFriendlyByteBuf buf) {
                return buf.readUtf(MAX_JSON);
            }

            @Override
            public void encode(RegistryFriendlyByteBuf buf, String value) {
                buf.writeUtf(value == null ? "" : value);
            }
        };
    }

    private static StreamCodec<RegistryFriendlyByteBuf, List<String>> stringListCodec() {
        return new StreamCodec<>() {
            @Override
            public List<String> decode(RegistryFriendlyByteBuf buf) {
                int size = buf.readVarInt();
                List<String> list = new ArrayList<>();
                for (int i = 0; i < size; i++) list.add(buf.readUtf(MAX_JSON));
                return list;
            }

            @Override
            public void encode(RegistryFriendlyByteBuf buf, List<String> value) {
                buf.writeVarInt(value.size());
                for (String s : value) buf.writeUtf(s == null ? "" : s);
            }
        };
    }

    /** S→C：打开同步页面。 */
    public record OpenSyncScreenPayload() implements CustomPacketPayload {
        public static final Type<OpenSyncScreenPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Lucine.MODID, "open_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenSyncScreenPayload> CODEC =
                StreamCodec.unit(new OpenSyncScreenPayload());

        @Override
        public Type<OpenSyncScreenPayload> type() {
            return TYPE;
        }
    }

    /** S→C：从服务器下发对话列表 ID 列表。 */
    public record SyncChatListIdsPayload(List<String> ids) implements CustomPacketPayload {
        public static final Type<SyncChatListIdsPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Lucine.MODID, "sync_chatlist_ids"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncChatListIdsPayload> CODEC =
                new StreamCodec<>() {
                    private final StreamCodec<RegistryFriendlyByteBuf, List<String>> inner = stringListCodec();

                    @Override
                    public SyncChatListIdsPayload decode(RegistryFriendlyByteBuf buf) {
                        return new SyncChatListIdsPayload(inner.decode(buf));
                    }

                    @Override
                    public void encode(RegistryFriendlyByteBuf buf, SyncChatListIdsPayload value) {
                        inner.encode(buf, value.ids());
                    }
                };

        @Override
        public Type<SyncChatListIdsPayload> type() {
            return TYPE;
        }
    }

    /** S→C：服务端下发全部对话列表文件。文件名与内容成对传输。 */
    public record ServerChatListsPayload(List<String> names, List<String> contents) implements CustomPacketPayload {
        public static final Type<ServerChatListsPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Lucine.MODID, "server_chatlists"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ServerChatListsPayload> CODEC =
                new StreamCodec<>() {
                    private final StreamCodec<RegistryFriendlyByteBuf, List<String>> inner = stringListCodec();

                    @Override
                    public ServerChatListsPayload decode(RegistryFriendlyByteBuf buf) {
                        return new ServerChatListsPayload(inner.decode(buf), inner.decode(buf));
                    }

                    @Override
                    public void encode(RegistryFriendlyByteBuf buf, ServerChatListsPayload value) {
                        inner.encode(buf, value.names());
                        inner.encode(buf, value.contents());
                    }
                };

        @Override
        public Type<ServerChatListsPayload> type() {
            return TYPE;
        }
    }

    /** C→S：客户端上传勾选的对话列表文件。文件名与内容成对传输。 */
    public record UploadPayload(List<String> names, List<String> contents) implements CustomPacketPayload {
        public static final Type<UploadPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Lucine.MODID, "upload"));
        public static final StreamCodec<RegistryFriendlyByteBuf, UploadPayload> CODEC =
                new StreamCodec<>() {
                    private final StreamCodec<RegistryFriendlyByteBuf, List<String>> inner = stringListCodec();

                    @Override
                    public UploadPayload decode(RegistryFriendlyByteBuf buf) {
                        return new UploadPayload(inner.decode(buf), inner.decode(buf));
                    }

                    @Override
                    public void encode(RegistryFriendlyByteBuf buf, UploadPayload value) {
                        inner.encode(buf, value.names());
                        inner.encode(buf, value.contents());
                    }
                };

        @Override
        public Type<UploadPayload> type() {
            return TYPE;
        }
    }

    /** 服务端下发自己的全部 chatlist 文件；按累计大小分片，避免单包超限。 */
    public static void sendChatListsTo(net.minecraft.server.level.ServerPlayer player) {
        List<java.util.Map.Entry<String, String>> files = DataManager.INSTANCE.serverChatListFiles();
        if (files.isEmpty()) return;
        List<String> names = new ArrayList<>();
        List<String> contents = new ArrayList<>();
        int bytes = 0;
        final int BATCH_LIMIT = 512 * 1024;
        for (var entry : files) {
            int size = entry.getKey().getBytes(StandardCharsets.UTF_8).length
                    + entry.getValue().getBytes(StandardCharsets.UTF_8).length;
            if (!names.isEmpty() && bytes + size > BATCH_LIMIT) {
                PacketDistributor.sendToPlayer(player, new ServerChatListsPayload(names, contents));
                names = new ArrayList<>();
                contents = new ArrayList<>();
                bytes = 0;
            }
            names.add(entry.getKey());
            contents.add(entry.getValue());
            bytes += size;
        }
        if (!names.isEmpty()) {
            PacketDistributor.sendToPlayer(player, new ServerChatListsPayload(names, contents));
        }
        Debug.log("SYNC", "下发服务端对话列表 {} 个文件给 {}", files.size(),
                player.getGameProfile().getName());
    }

    @EventBusSubscriber(modid = Lucine.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() {
        }

        @SubscribeEvent
        public static void register(RegisterPayloadHandlersEvent event) {
            PayloadRegistrar registrar = event.registrar("1");
            registrar.playToClient(OpenSyncScreenPayload.TYPE, OpenSyncScreenPayload.CODEC,
                    (payload, context) -> withClient(context, ClientHandler::openSyncScreen));
            registrar.playToClient(SyncChatListIdsPayload.TYPE, SyncChatListIdsPayload.CODEC,
                    (payload, context) -> withClient(context,
                            () -> ClientHandler.onServerList(payload.ids())));
            registrar.playToClient(ServerChatListsPayload.TYPE, ServerChatListsPayload.CODEC,
                    (payload, context) -> withClient(context,
                            () -> ClientHandler.onServerChatLists(payload.names(), payload.contents())));
            registrar.playToServer(UploadPayload.TYPE, UploadPayload.CODEC,
                    (payload, context) -> context.enqueueWork(() -> onUpload(context, payload)));
        }

        private static void onUpload(IPayloadContext context, UploadPayload payload) {
            if (!(context.player() instanceof net.minecraft.server.level.ServerPlayer player)) return;
            if (!player.hasPermissions(2)) {
                context.disconnect(Component.literal("你没有权限上传对话列表。"));
                return;
            }
            List<java.util.Map.Entry<String, String>> files = new ArrayList<>();
            for (int i = 0; i < payload.names().size() && i < payload.contents().size(); i++) {
                files.add(java.util.Map.entry(payload.names().get(i), payload.contents().get(i)));
            }
            int count = DataManager.INSTANCE.acceptUploads(files);
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                    new SyncChatListIdsPayload(new ArrayList<>(DataManager.INSTANCE.chatLists().keySet())));
            // 上传后服务端列表已变，回灌全部文件给该玩家，保证本地与服务端一致
            sendChatListsTo(player);
            Lucine.LOGGER.info("玩家 {} 上传了 {} 个对话列表文件",
                    player.getGameProfile().getName(), count);
        }

        private static void withClient(IPayloadContext context, Runnable action) {
            if (!FMLLoader.getDist().isClient()) return;
            context.enqueueWork(action);
        }
    }
}
