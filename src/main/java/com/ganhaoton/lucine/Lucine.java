package com.ganhaoton.lucine;

import com.ganhaoton.lucine.command.IdArgument;
import com.ganhaoton.lucine.Debug;
import com.ganhaoton.lucine.data.DataManager;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(Lucine.MODID)
public final class Lucine {
    public static final String MODID = "lucine";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Lucine(IEventBus modEventBus) {
        Debug.log("INIT", "构造开始 debug={}", Debug.ENABLED);
        IdArgument.register(modEventBus);
        Debug.log("INIT", "IdArgument 已注册");
        try {
            DataManager.INSTANCE.load();
            Debug.log("INIT", "数据加载完成 chatlist={} bindings={}",
                    DataManager.INSTANCE.chatLists().size(), DataManager.INSTANCE.bindings().size());
        } catch (Throwable t) {
            LOGGER.error("露景泉数据加载失败", t);
            throw t;
        }
        LOGGER.info("Fountain of Lucine / 露景泉 已加载");
    }
}
