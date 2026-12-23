package page.novis.limbowait;

import com.google.inject.Inject;
import com.velocitypowered.api.event.EventTask;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.player.PlayerChooseInitialServerEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** Keeps players in limbo while AutoStopper starts the backend, so the client does not time out. */
@Plugin(id = "limbowait", name = "LimboWait", version = BuildConstants.VERSION, authors = {"novis"})
public final class LimboWaitPlugin {
    // Must match the server names in velocity.toml.
    private static final String LIMBO = "limbo";
    private static final String BACKEND = "lobby";
    private static final Duration PING_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration START_TIMEOUT = Duration.ofSeconds(180);
    private static final Duration REFRESH = Duration.ofSeconds(2);

    private final ProxyServer proxy;
    private final Set<UUID> redirected = ConcurrentHashMap.newKeySet();
    private final Map<UUID, ScheduledTask> notices = new ConcurrentHashMap<>();

    @Inject
    public LimboWaitPlugin(ProxyServer proxy) {
        this.proxy = proxy;
    }

    // LibreLogin picks the initial server at -32767; this has to run after it.
    @Subscribe(priority = Short.MIN_VALUE)
    public EventTask onChooseInitialServer(PlayerChooseInitialServerEvent event) {
        Optional<RegisteredServer> chosen = event.getInitialServer().filter(LimboWaitPlugin::isBackend);
        Optional<RegisteredServer> limbo = proxy.getServer(LIMBO);
        if (chosen.isEmpty() || limbo.isEmpty()) {
            return null;
        }
        return EventTask.resumeWhenComplete(isUp(chosen.get()).thenAccept(up -> {
            if (!up) {
                redirected.add(event.getPlayer().getUniqueId());
                event.setInitialServer(limbo.get());
            }
        }));
    }

    @Subscribe
    public void onPostConnect(ServerPostConnectEvent event) {
        Player player = event.getPlayer();
        if (redirected.remove(player.getUniqueId())) {
            // AutoStopper denies this attempt, starts the backend and reconnects the player itself.
            proxy.getServer(BACKEND).ifPresent(backend -> player.createConnectionRequest(backend).connect());
        }
    }

    // Runs before AutoStopper denies the event, while the target is still visible.
    @Subscribe(priority = Short.MAX_VALUE)
    public void onPreConnect(ServerPreConnectEvent event) {
        Player player = event.getPlayer();
        event.getResult().getServer()
                .filter(LimboWaitPlugin::isBackend)
                .filter(target -> isInLimbo(player))
                .ifPresent(target -> isUp(target).thenAccept(up -> {
                    if (!up) {
                        startNotice(player);
                    }
                }));
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        redirected.remove(id);
        stopNotice(id);
    }

    private void startNotice(Player player) {
        long deadline = System.nanoTime() + START_TIMEOUT.toNanos();
        notices.computeIfAbsent(player.getUniqueId(), id -> proxy.getScheduler()
                .buildTask(this, () -> {
                    if (!player.isActive() || !isInLimbo(player)) {
                        stopNotice(id);
                    } else if (System.nanoTime() > deadline) {
                        stopNotice(id);
                        player.sendMessage(Component.text(
                                "伺服器啟動失敗，請重新連線。 / The server failed to start. Please reconnect.",
                                NamedTextColor.RED));
                    } else {
                        player.sendActionBar(Component.text(
                                "伺服器啟動中，請稍候… / Waiting for server startup…",
                                NamedTextColor.YELLOW));
                    }
                })
                .repeat(REFRESH.toMillis(), TimeUnit.MILLISECONDS)
                .schedule());
    }

    private void stopNotice(UUID id) {
        ScheduledTask task = notices.remove(id);
        if (task != null) {
            task.cancel();
        }
    }

    private static boolean isBackend(RegisteredServer server) {
        return server.getServerInfo().getName().equals(BACKEND);
    }

    private static boolean isInLimbo(Player player) {
        return player.getCurrentServer()
                .map(connection -> connection.getServerInfo().getName().equals(LIMBO))
                .orElse(false);
    }

    private static CompletableFuture<Boolean> isUp(RegisteredServer server) {
        return server.ping()
                .orTimeout(PING_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)
                .handle((ping, error) -> error == null);
    }
}
