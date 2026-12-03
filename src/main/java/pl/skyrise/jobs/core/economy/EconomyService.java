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

    /**
     * Zwraca aktualny stan konta. Gdy ekonomia jest wyłączona zwraca 0.
     */
    public double balance(OfflinePlayer player) {
        if (economy == null || player == null) return 0.0D;
        try {
            return economy.getBalance(player);
        } catch (Throwable throwable) {
            plugin.getLogger().warning("Nie udało się pobrać stanu konta: " + throwable.getMessage());
            return 0.0D;
        }
    }

    /**
     * Czy gracz ma tyle pieniędzy. Gdy ekonomia jest wyłączona - brak blokady (true).
     */
    public boolean canAfford(OfflinePlayer player, double amount) {
        if (economy == null || amount <= 0) return true;
        return balance(player) + 1.0E-6D >= amount;
    }

    /**
     * Pobiera pieniądze. Zwraca true tylko gdy operacja się powiodła.
     */
    public boolean withdraw(OfflinePlayer player, double amount) {
        if (economy == null || amount <= 0) return true;
        try {
            net.milkbowl.vault.economy.EconomyResponse response = economy.withdrawPlayer(player, amount);
            return response != null && response.transactionSuccess();
        } catch (Throwable throwable) {
            plugin.getLogger().warning("Nie udało się pobrać pieniędzy: " + throwable.getMessage());
            return false;
        }
    }
}
