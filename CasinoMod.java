package de.casinomod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class CasinoMod implements ClientModInitializer {
    private static KeyBinding openKey;

    @Override
    public void onInitializeClient() {
        // Taste K (in den Steuerungs-Einstellungen änderbar)
        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("casinomod", "main"));
        openKey = KeyBindingHelper.registerKeyBinding(
            new KeyBinding("key.casinomod.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, category));

        // /casino als Alternative
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("casino").executes(ctx -> {
                MinecraftClient mc = MinecraftClient.getInstance();
                mc.send(() -> mc.setScreen(new CasinoScreen()));
                return 1;
            })));

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) Casino.I.onMessage(message.getString());
        });

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (openKey.wasPressed()) {
                if (mc.currentScreen == null && mc.player != null) mc.setScreen(new CasinoScreen());
            }
            Casino.I.tick(mc);
        });
    }
}
