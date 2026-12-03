package pl.skyrise.jobs.core.bossbar;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.time.Duration;

public interface JobBossBarProvider {
    Component title(Player player, Duration elapsed);
    float progress(Player player, Duration elapsed);
    BossBar.Color color();

    default BossBar.Overlay overlay() {
        return BossBar.Overlay.PROGRESS;
    }
}
