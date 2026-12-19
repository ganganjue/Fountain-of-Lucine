package com.ganhaoton.lucine.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 一个对话列表：config/chatlist/&lt;对话列表ID&gt;.json 的内容。 */
public final class ChatList {
    /** 与 Listen to me 一致：不带命名空间的 ID 补 listentome: */
    public static final String DEFAULT_NAMESPACE = "listentome";

    private final String id;
    private String ver = "1.0.0";
    private String title = "";
    private final List<Content> contents = new ArrayList<>();
    private Achievement achievement;

    /** 一组触发物品 + 对应的对话页。 */
    public record Content(List<String> items, List<Dialog> dialogs) {
    }

    /** 一页对话：page 页码，title/text 为 [文本, 颜色?]。 */
    public record Dialog(int page, List<String> title, List<String> text) {
    }

    /** 读完对话后弹出的成就：id + [大标题, 颜色?]。 */
    public record Achievement(String id, List<String> title) {
    }

    public ChatList(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public String ver() {
        return ver;
    }

    public void ver(String ver) {
        this.ver = ver == null ? "1.0.0" : ver;
    }

    public String title() {
        return title;
    }

    public void title(String title) {
        this.title = title == null ? "" : title;
    }

    public List<Content> contents() {
        return contents;
    }

    public Achievement achievement() {
        return achievement;
    }

    public void achievement(Achievement achievement) {
        this.achievement = achievement;
    }

    /** 按物品 ID 找匹配的内容项；同一物品出现在多项时取第一项。 */
    public Content findContent(String itemId) {
        if (itemId == null) return null;
        for (Content c : contents) {
            if (c.items().contains(itemId)) return c;
        }
        return null;
    }

    /** 把内容项的对话页按 page 升序返回。 */
    public static List<Dialog> sortedDialogs(Content content) {
        List<Dialog> copy = new ArrayList<>(content.dialogs());
        copy.sort(Comparator.comparingInt(Dialog::page));
        return copy;
    }

    /** ID 不带命名空间时补 listentome: */
    public static String normalizeId(String raw) {
        if (raw == null || raw.isBlank()) return DEFAULT_NAMESPACE + ":unnamed";
        return raw.contains(":") ? raw : DEFAULT_NAMESPACE + ":" + raw;
    }

    /** Windows 文件名不允许 ':' 与 '/'，与 Listen to me 的 DataManager.fileName 保持一致。 */
    public static String fileName(String id) {
        return id.replace(":", "__").replace("/", "$$") + ".json";
    }

    /** 从文件名反推 ID；JSON 内带 id 字段时优先用字段值。 */
    public static String idFromFileName(String fileName) {
        String base = fileName.endsWith(".json")
                ? fileName.substring(0, fileName.length() - 5) : fileName;
        return base.replace("$$", "/").replace("__", ":");
    }

    /**
     * 生成供 Listen to me 使用的对话 ID：lucine:&lt;列表短ID&gt;_&lt;物品ID&gt;。
     * 列表 ID 的默认命名空间 {@code listentome:} 会被剥掉，避免生成的 ID 里出现 listentome。
     * 例如 listId=listentome:0、item=minecraft:stick → lucine:0_minecraft:stick。
     * 非默认命名空间（如 foo:bar）原样保留，防止跨命名空间撞 ID。
     */
    public static String dialogueId(String listId, String itemId) {
        String base = listId == null ? "unnamed" : listId;
        String prefix = DEFAULT_NAMESPACE + ":";
        if (base.startsWith(prefix)) base = base.substring(prefix.length());
        return "lucine:" + base + "_" + itemId;
    }

    public static ChatList create(String id, String title) {
        ChatList list = new ChatList(id);
        list.title(title == null || title.isBlank() ? id : title);
        return list;
    }

    public static ChatList fromJson(String id, String json) {
        ChatList list = new ChatList(id);
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        if (root.has("ver") && root.get("ver").isJsonPrimitive()) {
            list.ver(root.get("ver").getAsString());
        }
        if (root.has("title") && root.get("title").isJsonPrimitive()) {
            list.title(root.get("title").getAsString());
        }
        JsonElement contentEl = root.get("Content");
        if (contentEl != null && contentEl.isJsonArray()) {
            for (JsonElement el : contentEl.getAsJsonArray()) {
                if (!el.isJsonObject()) continue;
                JsonObject co = el.getAsJsonObject();
                List<String> items = strings(co.get("item"));
                List<Dialog> dialogs = new ArrayList<>();
                JsonElement dEl = co.get("Dialog");
                if (dEl != null && dEl.isJsonArray()) {
                    for (JsonElement de : dEl.getAsJsonArray()) {
                        if (!de.isJsonObject()) continue;
                        JsonObject d = de.getAsJsonObject();
                        int page = d.has("page") && d.get("page").isJsonPrimitive()
                                ? d.get("page").getAsInt() : 0;
                        dialogs.add(new Dialog(page, strings(d.get("title")), strings(d.get("text"))));
                    }
                }
                list.contents.add(new Content(items, dialogs));
            }
        }
        JsonElement achEl = root.get("achievement");
        if (achEl != null && achEl.isJsonObject()) {
            JsonObject ao = achEl.getAsJsonObject();
            String achId = ao.has("id") && ao.get("id").isJsonPrimitive()
                    ? normalizeId(ao.get("id").getAsString()) : null;
            if (achId != null) {
                list.achievement = new Achievement(achId, strings(ao.get("title")));
            }
        }
        return list;
    }

    private static List<String> strings(JsonElement el) {
        List<String> result = new ArrayList<>();
        if (el == null || el.isJsonNull()) return result;
        if (el.isJsonPrimitive()) {
            result.add(el.getAsString());
        } else if (el.isJsonArray()) {
            for (JsonElement e : el.getAsJsonArray()) {
                result.add(e.isJsonNull() ? "" : e.getAsString());
            }
        }
        return result;
    }

    public String toJsonString() {
        JsonObject root = new JsonObject();
        root.addProperty("ver", ver);
        root.addProperty("title", title);
        JsonArray contentArray = new JsonArray();
        for (Content c : contents) {
            JsonObject co = new JsonObject();
            co.add("item", arrayOf(c.items()));
            JsonArray dialogs = new JsonArray();
            for (Dialog d : c.dialogs()) {
                JsonObject dJson = new JsonObject();
                dJson.addProperty("page", d.page());
                dJson.add("title", arrayOf(d.title()));
                dJson.add("text", arrayOf(d.text()));
                dialogs.add(dJson);
            }
            co.add("Dialog", dialogs);
            contentArray.add(co);
        }
        root.add("Content", contentArray);
        if (achievement != null) {
            JsonObject ao = new JsonObject();
            ao.addProperty("id", achievement.id());
            ao.add("title", arrayOf(achievement.title()));
            root.add("achievement", ao);
        }
        return GSON.toJson(root);
    }

    private static JsonArray arrayOf(List<String> values) {
        JsonArray array = new JsonArray();
        for (String v : values) array.add(v == null ? "" : v);
        return array;
    }

    private static final com.google.gson.Gson GSON = new com.google.gson.GsonBuilder()
            .setPrettyPrinting().disableHtmlEscaping().create();

    /** 读文件时用：从磁盘 JSON 读取并保留原始 id 字段（若存在）。 */
    public static ChatList fromDisk(String fallbackId, java.nio.file.Path path) throws java.io.IOException {
        String json = java.nio.file.Files.readString(path, StandardCharsets.UTF_8);
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        String id = root.has("id") && root.get("id").isJsonPrimitive()
                ? root.get("id").getAsString() : fallbackId;
        return fromJson(id, json);
    }
}
