package pl.skyrise.jobs.core.economy;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;
import pl.skyrise.jobs.SkyRiseJobsPlugin;

public final class EconomyService {

    private final SkyRiseJobsPlugin plugin;
    private Economy economy;

    public EconomyService(SkyRiseJobsPlugin plugin) {
        this.plugin = plugin;
        setup();
    }

    private void setup() {
        if (!plugin.getConfig().getBoolean("economy.vault-enabled", true)) return;
        if (plugin.getServer().getPluginManager().getPlugin("Vault") == null) return;

        RegisteredServiceProvider<Economy> provider = plugin.getServer().getServicesManager().getRegistration(Economy.class);
        if (provider != null) this.economy = provider.getProvider();
    }

    public boolean isEnabled() {
        return economy != null;
    }

    public Economy getEconomy() {
        return economy;
    }

    public void deposit(OfflinePlayer player, double amount) {
        if (economy == null || amount <= 0) return;
        economy.depositPlayer(player, amount);
    }

    public void withdraw(OfflinePlayer player, double amount) {
        if (economy == null || amount <= 0) return;
        economy.withdrawPlayer(player, amount);
    }
}
