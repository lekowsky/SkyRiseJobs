package pl.skyrise.jobs.features.volunteer.managers;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.gui.Gui;
import pl.skyrise.jobs.core.gui.GuiButton;
import pl.skyrise.jobs.core.util.ItemBuilder;
import pl.skyrise.jobs.features.volunteer.VolunteerFeature;
import pl.skyrise.jobs.features.volunteer.model.AnimalDefinition;
import pl.skyrise.jobs.features.volunteer.model.VolunteerSession;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class VolunteerGuiManager {

    public static final String NPC_TITLE = "§7Praca: §x§F§F§B§3§4§7§lWolontariusz";
    public static final String GUI_TITLE = "§x§F§F§B§3§4§7§lWolontariusz";
    private static final Material BORDER = Material.ORANGE_STAINED_GLASS_PANE;

    private final VolunteerFeature feature;

    public VolunteerGuiManager(VolunteerFeature feature) {
        this.feature = feature;
    }

    /**
     * Główne GUI sklonowane układem z Mycia Okien: 27 slotów, ramka z szyb,
     * statystyki po lewej, akcja w środku, wybór zwierząt/ulepszenia/instrukcja po prawej.
     */
    public void openMainMenu(Player player) {
        Gui gui = new Gui("volunteer:main", GUI_TITLE, 3);
        fillBorder(gui, 3);

        int level = feature.data().level(player);
        int maxLevel = feature.configManager().maxLevel();
        int xp = feature.data().xp(player);
        int nextLevelXp = level >= maxLevel ? 0 : feature.configManager().xpForNextLevel(level);
        int progress = level >= maxLevel ? 100 : Math.min(100, (xp * 100) / Math.max(1, nextLevelXp));

        gui.setButton(11, new GuiButton(new ItemBuilder(Material.PLAYER_HEAD)
                .skullOwner(player.getName())
                .name("#ffb347&lTwoje statystyki")
                .lore(" ",
                        "&7Poziom: &f" + level + " &7/ &f" + maxLevel,
                        "&7Doświadczenie: &f" + xp + "&7/&f" + nextLevelXp + " &7(" + progress + "%)",
                        "&7Łącznie zarobione: &6" + String.format(Locale.US, "%.2f", feature.data().totalEarned(player)) + " $",
                        "&7Punkty umiejętności: &b" + feature.data().points(player),
                        "&7Premia do zarobku: &a+" + String.format(Locale.US, "%.0f", payoutBonus(player) * 100.0D) + "%",
                        " ")
                .build(), null));

        if (feature.manager().session(player).isEmpty()) {
            gui.setButton(13, new GuiButton(new ItemBuilder(Material.LIME_WOOL)
                    .name("&a&lRozpocznij spacer")
                    .lore("&7Kliknij, aby wybrać zwierzę", "&7i rozpocząć zlecenie.")
                    .build(), (clicker, event) -> openAnimalCategoryMenu(clicker)));
        } else {
            VolunteerSession session = feature.manager().session(player).orElseThrow();
            if (session.readyToComplete()) {
                gui.setButton(13, new GuiButton(new ItemBuilder(Material.GOLD_INGOT)
                        .name("&6&lZakończ spacer")
                        .lore("&7Prowadzone zwierzęta: &f" + session.animals().size() + "&7/&f" + feature.configManager().maxAnimals(),
                                "&7Uczciwy dystans: &f" + Math.round(session.walkedDistance()) + " bloków",
                                "&aKliknij, aby odebrać wypłatę i punkty.")
                        .build(), (clicker, event) -> {
                    clicker.closeInventory();
                    feature.manager().finishWalk(clicker);
                }));
            } else {
                gui.setButton(13, new GuiButton(new ItemBuilder(Material.GOLD_INGOT)
                        .name("&6&lZakończ spacer")
                        .lore("&7Prowadzone zwierzęta: &f" + session.animals().size() + "&7/&f" + feature.configManager().maxAnimals(),
                                "&7Uczciwy dystans: &f" + Math.round(session.walkedDistance()) + " bloków",
                                "&7Wróć do szefa i kliknij,", "&7gdy spacer będzie gotowy.")
                        .build(), (clicker, event) -> {
                    clicker.closeInventory();
                    feature.manager().finishWalk(clicker);
                }));
            }
        }

        gui.setButton(14, new GuiButton(new ItemBuilder(Material.ENCHANTED_BOOK)
                .name("#ffb347&lDrzewko umiejętności")
                .lore("&7Wydaj punkty, aby ulepszyć", "&7swoją pracę opiekuna zwierząt.")
                .build(), (clicker, event) -> openSkillsMenu(clicker)));

        gui.setButton(15, new GuiButton(new ItemBuilder(Material.BOOK)
                .name("&e&lJak pracować?")
                .lore("&71. Wybierz zlecenie i zwierzę.",
                        "&72. Prowadź zwierzę po trasie.",
                        "&73. Nie oddalaj się za daleko.",
                        "&74. Nie dopuść do śmierci zwierzęcia.",
                        "&75. Wróć do szefa i kliknij", "&7   Zakończ spacer.")
                .glow()
                .build(), null));

        feature.plugin().guis().open(player, gui);
    }

    public void openAnimalCategoryMenu(Player player) {
        Gui gui = new Gui("volunteer:animals:categories", GUI_TITLE, 3);
        fillBorder(gui, 3);

        setCategoryButton(gui, player, 11, "basic", Material.BONE);
        setCategoryButton(gui, player, 13, "home", Material.CARROT);
        setCategoryButton(gui, player, 15, "farm", Material.WHEAT);
        gui.setButton(22, new GuiButton(new ItemBuilder(Material.ARROW).name("&c&lPowrót").build(), (clicker, event) -> openMainMenu(clicker)));

        feature.plugin().guis().open(player, gui);
    }

    public void openAnimalListMenu(Player player, String category) {
        Gui gui = new Gui("volunteer:animals:" + category, GUI_TITLE, 3);
        fillBorder(gui, 3);

        List<AnimalDefinition> animals = new ArrayList<>(feature.configManager().animals().values().stream()
                .filter(animal -> animal.category().equalsIgnoreCase(category))
                .toList());
        int[] slots = centeredAnimalSlots(animals.size());
        for (int i = 0; i < animals.size() && i < slots.length; i++) {
            setAnimalButton(gui, player, slots[i], animals.get(i));
        }
        gui.setButton(22, new GuiButton(new ItemBuilder(Material.ARROW).name("&c&lPowrót").build(), (clicker, event) -> openAnimalCategoryMenu(clicker)));
        feature.plugin().guis().open(player, gui);
    }

    public void openSkillsMenu(Player player) {
        Gui gui = new Gui("volunteer:skills", GUI_TITLE, 4);
        fillBorder(gui, 4);

        gui.setButton(4, new GuiButton(new ItemBuilder(Material.EXPERIENCE_BOTTLE)
                .name("#ffb347Dostępne punkty: &f" + feature.data().points(player))
                .build(), null));

        ConfigurationSection section = feature.config().getConfigurationSection("skills");
        if (section != null) {
            int slot = 11;
            for (String skillId : section.getKeys(false)) {
                int level = feature.data().skillLevel(player, skillId);
                int max = feature.config().getInt("skills." + skillId + ".max-level", 1);
                int next = level + 1;
                int cost = feature.config().getInt("skills." + skillId + ".cost-per-level." + next, 0);
                int requiredPlayerLevel = feature.config().getInt("skills." + skillId + ".required-player-level", 1);
                int playerLevel = feature.data().level(player);
                String name = feature.config().getString("skills." + skillId + ".name", skillId);
                String status = playerLevel < requiredPlayerLevel
                        ? "&cWymagany poziom pracy: " + requiredPlayerLevel
                        : (level >= max ? "&aMaksymalny poziom" : "&eKoszt ulepszenia: &f" + cost + " punktów");
                gui.setButton(slot, new GuiButton(new ItemBuilder(skillIcon(skillId))
                        .name("#ffb347&l" + name + " &7[&f" + level + "&7/&f" + max + "&7]")
                        .lore("&7" + skillDescription(skillId), "&7Wymagany poziom: &f" + requiredPlayerLevel, "&7Twój poziom: &f" + playerLevel, " ", status)
                        .build(), (clicker, event) -> {
                    feature.manager().upgradeSkill(clicker, skillId);
                    openSkillsMenu(clicker);
                }));
                slot += 2;
                if (slot > 15) slot = 20;
            }
        }

        gui.setButton(31, new GuiButton(new ItemBuilder(Material.ARROW).name("&c&lPowrót").build(), (clicker, event) -> openMainMenu(clicker)));
        feature.plugin().guis().open(player, gui);
    }

    private int[] centeredAnimalSlots(int count) {
        return switch (Math.max(1, Math.min(5, count))) {
            case 1 -> new int[]{13};
            case 2 -> new int[]{12, 14};
            case 3 -> new int[]{11, 13, 15};
            case 4 -> new int[]{10, 12, 14, 16};
            default -> new int[]{10, 11, 13, 15, 16};
        };
    }

    private void setCategoryButton(Gui gui, Player player, int slot, String category, Material icon) {
        long total = feature.configManager().animals().values().stream()
                .filter(animal -> animal.category().equalsIgnoreCase(category))
                .count();
        long unlockedAnimals = feature.configManager().animals().values().stream()
                .filter(animal -> animal.category().equalsIgnoreCase(category))
                .filter(animal -> feature.data().unlocked(player, animal.id(), animal.unlockCostPu()))
                .count();

        gui.setButton(slot, new GuiButton(new ItemBuilder(icon)
                .name("#ffb347&l" + feature.configManager().categoryName(category))
                .lore("&7Zwierzęta kupione: &f" + unlockedAnimals + "&7/&f" + total,
                        "&aKliknij, aby wybrać zwierzę.")
                .build(), (clicker, event) -> openAnimalListMenu(clicker, category)));
    }

    private void setAnimalButton(Gui gui, Player player, int slot, AnimalDefinition animal) {
        boolean levelMet = feature.data().level(player) >= animal.requiredLevel();
        boolean unlocked = feature.data().unlocked(player, animal.id(), animal.unlockCostPu());
        gui.setButton(slot, new GuiButton(new ItemBuilder(animal.icon())
                .name((unlocked && levelMet ? "&a&l" : "&c&l") + animal.name())
                .lore("&7Wymagany poziom: &f" + animal.requiredLevel(),
                        "&7Twój poziom: &f" + feature.data().level(player),
                        "&7Mnożnik wypłaty: &e×" + animal.multiplier(),
                        "&7Wypłata rośnie z każdym uczciwie", "&7przejściem kolejnych bloków.",
                        " ",
                        !levelMet ? "&cMasz za niski poziom." : (unlocked ? "&aKliknij, aby dodać do spaceru." : "&cZablokowane"),
                        unlocked || !levelMet ? "" : "&7Koszt zwierzęcia: &e" + animal.unlockCostPu() + " punktów")
                .build(), (clicker, event) -> {
            if (feature.data().level(clicker) < animal.requiredLevel()) {
                feature.sendWarning(clicker, "Potrzebujesz poziomu " + animal.requiredLevel() + ", aby odblokować to zwierzę.");
                return;
            }
            if (!feature.data().unlocked(clicker, animal.id(), animal.unlockCostPu())) {
                feature.manager().tryUnlockAnimal(clicker, animal);
                openAnimalListMenu(clicker, animal.category());
            } else {
                feature.manager().addAnimal(clicker, animal);
                openAnimalListMenu(clicker, animal.category());
            }
        }));
    }

    private double payoutBonus(Player player) {
        return feature.data().skillLevel(player, "better_pay") * feature.config().getDouble("skills.better_pay.payout-bonus-per-level", 0.08D);
    }

    private Material skillIcon(String skillId) {
        return switch (skillId) {
            case "faster_walk" -> Material.FEATHER;
            case "better_pay" -> Material.GOLD_INGOT;
            case "lower_penalty" -> Material.SHIELD;
            default -> Material.EMERALD;
        };
    }

    private String skillDescription(String skillId) {
        return switch (skillId) {
            case "faster_walk" -> "Zwiększa szybkość chodzenia podczas spaceru.";
            case "better_pay" -> "Zwiększa wypłatę za ukończone spacery.";
            case "lower_penalty" -> "Zmniejsza kary za błędy podczas opieki.";
            default -> "Ulepszenie pracy wolontariusza.";
        };
    }

    private void fillBorder(Gui gui, int rows) {
        var pane = new ItemBuilder(BORDER).name(" ").build();
        int size = rows * 9;
        for (int i = 0; i < size; i++) {
            if (i < 9 || i >= size - 9 || i % 9 == 0 || i % 9 == 8) {
                gui.setButton(i, new GuiButton(pane, null));
            }
        }
    }
}
