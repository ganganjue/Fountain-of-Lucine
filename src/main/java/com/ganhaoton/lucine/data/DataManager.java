package com.ganhaoton.lucine.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ganhaoton.lucine.Lucine;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** 本模组数据 + 生成给 Listen to me 的对话/成就文件。双端各持一个实例。 */
public final class DataManager {
    public static final DataManager INSTANCE = new DataManager();

    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting().disableHtmlEscaping().create();

    private final Map<String, ChatList> chatLists = new LinkedHashMap<>();
    private final Map<String, Binding> bindings = new LinkedHashMap<>();

    private DataManager() {
    }

    public Path chatListDir() {
        return FMLPaths.CONFIGDIR.get().resolve("chatlist");
    }

    public Path serverDir() {
        return FMLPaths.CONFIGDIR.get().resolve("server");
    }

    public Path bindingsFile() {
        return FMLPaths.CONFIGDIR.get().resolve("bindings.json");
    }

    /** Listen to me 自己的数据目录：本模组把对话/成就文件直接写进这里。 */
    public Path listenToMeChatDir() {
        return FMLPaths.CONFIGDIR.get().resolve("chat");
    }

    public Path listenToMeAchievementDir() {
        return FMLPaths.CONFIGDIR.get().resolve("achievement");
    }

    public Map<String, ChatList> chatLists() {
        return chatLists;
    }

    public Map<String, Binding> bindings() {
        return bindings;
    }

    public ChatList chatList(String id) {
        return chatLists.get(id);
    }

    public Binding bindingAt(int x, int y, int z) {
        return bindings.get(Binding.key(x, y, z));
    }

    /** 重新扫描全部数据，并把对话/成就文件重新生成到 Listen to me 的目录。 */
    public void load() {
        chatLists.clear();
        bindings.clear();
        ensureDirs();
        loadChatLists();
        loadBindings();
        regenerateListenToMeFiles();
        Lucine.LOGGER.info("露景泉数据已加载：对话列表 {} 个，坐标绑定 {} 处",
                chatLists.size(), bindings.size());
    }

    private void ensureDirs() {
        try {
            Files.createDirectories(chatListDir());
            Files.createDirectories(serverDir());
            Files.createDirectories(listenToMeChatDir());
            Files.createDirectories(listenToMeAchievementDir());
        } catch (IOException e) {
            Lucine.LOGGER.error("创建露景泉配置目录失败", e);
        }
    }

    private void loadChatLists() {
        try (Stream<Path> stream = Files.list(chatListDir())) {
            stream.filter(p -> p.toString().endsWith(".json")).sorted().forEach(path -> {
                try {
                    String fallback = ChatList.idFromFileName(path.getFileName().toString());
                    ChatList list = ChatList.fromDisk(fallback, path);
                    chatLists.put(list.id(), list);
                } catch (Exception e) {
                    Lucine.LOGGER.error("读取对话列表失败: {}", path, e);
                }
            });
        } catch (IOException e) {
            Lucine.LOGGER.error("扫描 chatlist 目录失败", e);
        }
    }

    private void loadBindings() {
        Path file = bindingsFile();
        if (!Files.isRegularFile(file)) return;
        try {
            JsonObject root = JsonParser.parseString(
                    Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray array = root.has("bindings") && root.get("bindings").isJsonArray()
                    ? root.get("bindings").getAsJsonArray() : new JsonArray();
            for (var el : array) {
                if (!el.isJsonObject()) continue;
                Binding b = Binding.fromJson(el.getAsJsonObject());
                if (!b.list().isBlank()) bindings.put(b.key(), b);
            }
        } catch (Exception e) {
            Lucine.LOGGER.error("读取 bindings.json 失败", e);
        }
    }

    /** 为每个 Content 的每个触发物品生成一份 Listen to me 对话文件。 */
    public void regenerateListenToMeFiles() {
        ensureDirs();
        int count = 0;
        for (ChatList list : chatLists.values()) {
            for (ChatList.Content content : list.contents()) {
                for (String item : content.items()) {
                    if (item == null || item.isBlank()) continue;
                    writeJson(listenToMeChatDir().resolve(
                                    ChatList.fileName(ChatList.dialogueId(list.id(), item))),
                            toListenToMeChat(list, content, item));
                    count++;
                }
            }
        }
        // 成就：只在本模组数据里声明且 Listen to me 尚无该文件时写入，避免覆盖别人的成就
        for (ChatList list : chatLists.values()) {
            ChatList.Achievement ach = list.achievement();
            if (ach == null || ach.id().isBlank()) continue;
            Path achFile = listenToMeAchievementDir().resolve(ChatList.fileName(ach.id()));
            if (!Files.exists(achFile)) {
                writeJson(achFile, toListenToMeAchievement(ach));
            }
        }
        Lucine.LOGGER.debug("已生成 {} 份 Listen to me 对话文件", count);
    }

    private JsonObject toListenToMeChat(ChatList list, ChatList.Content content, String item) {
        JsonObject root = new JsonObject();
        root.addProperty("id", ChatList.dialogueId(list.id(), item));
        List<ChatList.Dialog> dialogs = ChatList.sortedDialogs(content);
        root.addProperty("page", Math.max(1, dialogs.size()));
        if (list.achievement() != null && !list.achievement().id().isBlank()) {
            root.addProperty("achievement", list.achievement().id());
        }
        JsonArray titles = new JsonArray();
        JsonArray texts = new JsonArray();
        for (ChatList.Dialog d : dialogs) {
            titles.add(stringArray(d.title()));
            texts.add(stringArray(d.text()));
        }
        root.add("title", titles);
        root.add("text", texts);
        return root;
    }

    private JsonObject toListenToMeAchievement(ChatList.Achievement ach) {
        JsonObject root = new JsonObject();
        root.addProperty("id", ach.id());
        root.add("title", stringArray(ach.title()));
        return root;
    }

    private static JsonArray stringArray(List<String> values) {
        JsonArray array = new JsonArray();
        if (values == null || values.isEmpty()) {
            array.add("");
        } else {
            for (String v : values) array.add(v == null ? "" : v);
        }
        return array;
    }

    private void writeJson(Path path, JsonObject root) {
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Lucine.LOGGER.error("写入配置失败: {}", path, e);
        }
    }

    /* ---------------- 写操作（命令用） ---------------- */

    /** 创建空对话列表；已存在返回 false。 */
    public boolean createChatList(String id, String title) {
        if (id == null || id.isBlank() || chatLists.containsKey(id)) return false;
        ChatList list = ChatList.create(id, title);
        list.contents().add(new ChatList.Content(new ArrayList<>(), new ArrayList<>()));
        chatLists.put(id, list);
        saveChatList(list);
        return true;
    }

    public void saveChatList(ChatList list) {
        writeJson(chatListDir().resolve(ChatList.fileName(list.id())),
                JsonParser.parseString(list.toJsonString()).getAsJsonObject());
    }

    /** 给坐标绑定对话列表；同一坐标重复绑定会覆盖。 */
    public void addBinding(int x, int y, int z, String listId) {
        Binding b = new Binding(x, y, z, listId);
        bindings.put(b.key(), b);
        saveBindings();
    }

    /** 删除坐标绑定；listId 为空表示不校验列表 ID 直接删。 */
    public boolean deleteBinding(int x, int y, int z, String listId) {
        Binding existing = bindings.get(Binding.key(x, y, z));
        if (existing == null) return false;
        if (listId != null && !listId.isBlank() && !existing.list().equals(listId)) return false;
        bindings.remove(Binding.key(x, y, z));
        saveBindings();
        return true;
    }

    /** 删除对话列表注册（含其文件与相关坐标绑定）。 */
    public boolean deleteChatList(String id) {
        ChatList removed = chatLists.remove(id);
        if (removed == null) return false;
        try {
            Files.deleteIfExists(chatListDir().resolve(ChatList.fileName(id)));
        } catch (IOException e) {
            Lucine.LOGGER.error("删除对话列表文件失败", e);
        }
        bindings.values().removeIf(b -> b.list().equals(id));
        saveBindings();
        return true;
    }

    private void saveBindings() {
        JsonObject root = new JsonObject();
        JsonArray array = new JsonArray();
        bindings.values().forEach(b -> array.add(b.toJson()));
        root.add("bindings", array);
        writeJson(bindingsFile(), root);
    }

    /** 客户端保存从服务器同步下来的对话列表 ID 列表。 */
    public void saveServerList(String serverKey, List<String> ids) {
        JsonObject root = new JsonObject();
        JsonArray array = new JsonArray();
        ids.forEach(array::add);
        root.add("chatlist", array);
        try {
            Path file = serverDir().resolve(sha256(serverKey) + ".json");
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Lucine.LOGGER.error("写入服务器列表失败", e);
        }
    }

    /** 读取服务端自己的全部 chatlist 文件，供下发客户端。 */
    public List<Map.Entry<String, String>> serverChatListFiles() {
        List<Map.Entry<String, String>> files = new ArrayList<>();
        try (Stream<Path> stream = Files.list(chatListDir())) {
            stream.filter(p -> p.toString().endsWith(".json")).sorted().forEach(path -> {
                try {
                    files.add(Map.entry(path.getFileName().toString(),
                            Files.readString(path, StandardCharsets.UTF_8)));
                } catch (IOException e) {
                    Lucine.LOGGER.error("读取待下发对话列表失败: {}", path, e);
                }
            });
        } catch (IOException e) {
            Lucine.LOGGER.error("扫描待下发对话列表失败", e);
        }
        return files;
    }

    /** 客户端接收服务端下发的对话列表：服务端为准覆盖同名、补齐缺失；本地独有文件保留。 */
    public int applyServerChatLists(List<String> names, List<String> contents) {
        int count = 0;
        for (int i = 0; i < names.size() && i < contents.size(); i++) {
            String name = names.get(i);
            if (name == null || !name.endsWith(".json") || name.contains("..")
                    || name.contains("/") || name.contains("\\")) continue;
            try {
                Path target = chatListDir().resolve(name);
                Files.createDirectories(target.getParent());
                Files.writeString(target, contents.get(i), StandardCharsets.UTF_8);
                count++;
            } catch (IOException e) {
                Lucine.LOGGER.error("保存服务端对话列表失败: {}", name, e);
            }
        }
        return count;
    }

    public List<String> serverList(String serverKey) {
        Path file = serverDir().resolve(sha256(serverKey) + ".json");
        if (!Files.isRegularFile(file)) return new ArrayList<>();
        try {
            JsonObject root = JsonParser.parseString(
                    Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray array = root.has("chatlist") && root.get("chatlist").isJsonArray()
                    ? root.get("chatlist").getAsJsonArray() : new JsonArray();
            List<String> ids = new ArrayList<>();
            array.forEach(e -> ids.add(e.getAsString()));
            return ids;
        } catch (Exception e) {
            Lucine.LOGGER.error("读取服务器列表失败", e);
            return new ArrayList<>();
        }
    }

    /** 接收客户端上传的对话列表文件内容（sync 页面）。 */
    public int acceptUploads(List<Map.Entry<String, String>> files) {
        int count = 0;
        for (Map.Entry<String, String> entry : files) {
            String name = entry.getKey();
            if (name == null || !name.endsWith(".json") || name.contains("..")
                    || name.contains("/") || name.contains("\\")) continue;
            try {
                Path target = chatListDir().resolve(name);
                Files.createDirectories(target.getParent());
                Files.writeString(target, entry.getValue(), StandardCharsets.UTF_8);
                count++;
            } catch (IOException e) {
                Lucine.LOGGER.error("接收上传文件失败: {}", name, e);
            }
        }
        if (count > 0) load();
        return count;
    }

    public static String sha256(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) sb.append(String.format("%02x", b & 0xFF));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JVM 不支持 SHA-256", e);
        }
    }
}
