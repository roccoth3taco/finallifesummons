package summon;

import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;

public class SummonMod implements ModInitializer {
    static final String[] TYPES = {"cherry", "sun", "warden"};
    private final Map<UUID, String> choice = new HashMap<>();
    private final Map<UUID, Integer> age = new HashMap<>(); // negative = waiting to start

    public void onInitialize() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> age.put(handler.player.getUUID(), -60));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            age.remove(handler.player.getUUID());
            choice.remove(handler.player.getUUID());
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, ctx, env) -> {
            var root = Commands.literal("summonarrival");
            for (String type : TYPES) {
                root.then(Commands.literal(type).executes(c -> {
                    var p = c.getSource().getPlayer();
                    if (p != null) choice.put(p.getUUID(), type);
                    return 1;
                }));
            }
            root.then(Commands.literal("play").executes(c -> {
                var p = c.getSource().getPlayer();
                if (p != null) age.putIfAbsent(p.getUUID(), 0); // ignored while one is playing
                return 1;
            }));
            dispatcher.register(root);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var it = age.entrySet().iterator();
            while (it.hasNext()) {
                var e = it.next();
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (p == null) { it.remove(); continue; }
                int t = e.getValue();
                if (t == 0) summon(p, choice.getOrDefault(e.getKey(), "cherry"));
                if (t >= 440) it.remove(); else e.setValue(t + 1);
            }
        });
    }

    // Runs the summon that is built into the installed Life Series mod.
    private void summon(ServerPlayer p, String type) {
        ServerLevel w = p.level();
        try {
            Class<?> c = Class.forName("net.mat0u5.lifeseries.seasons.season.finallife.inbetween.ability.abilities.SummonAbility");
            String name = switch (type) { case "sun" -> "fallFromSun"; case "warden" -> "emergeFromGround"; default -> "appearInPetals"; };
            var m = type.equals("sun")
                    ? c.getDeclaredMethod(name, ServerPlayer.class, ServerPlayer.class, ServerLevel.class)
                    : c.getDeclaredMethod(name, ServerPlayer.class, ServerLevel.class);
            m.setAccessible(true);
            if (type.equals("sun")) m.invoke(null, p, p, w);
            else m.invoke(null, p, w);
        } catch (Throwable error) {
            error.printStackTrace();
            p.sendSystemMessage(Component.literal("Summon failed. Is Life Series installed? Check the server log."));
        }
    }
}
