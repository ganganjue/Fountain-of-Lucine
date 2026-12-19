package com.ganhaoton.lucine.data;

import com.google.gson.JsonObject;

/** 一条坐标绑定：某个方块坐标可触发哪个对话列表。 */
public record Binding(int x, int y, int z, String list) {

    public String key() {
        return key(x, y, z);
    }

    public static String key(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("x", x);
        root.addProperty("y", y);
        root.addProperty("z", z);
        root.addProperty("list", list);
        return root;
    }

    public static Binding fromJson(JsonObject obj) {
        int x = obj.has("x") && obj.get("x").isJsonPrimitive() ? obj.get("x").getAsInt() : 0;
        int y = obj.has("y") && obj.get("y").isJsonPrimitive() ? obj.get("y").getAsInt() : 0;
        int z = obj.has("z") && obj.get("z").isJsonPrimitive() ? obj.get("z").getAsInt() : 0;
        String list = obj.has("list") && obj.get("list").isJsonPrimitive()
                ? ChatList.normalizeId(obj.get("list").getAsString()) : "";
        return new Binding(x, y, z, list);
    }
}
