package uz.dostlar;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Mod tili: standart inglizcha, config/nexo-language.txt ichida "uz" bo'lsa o'zbekcha. */
final class L {
    static boolean uz = load();

    static String t(String en, String uzText) {
        return uz ? uzText : en;
    }

    static void toggle() {
        uz = !uz;
        try {
            Files.writeString(file(), uz ? "uz" : "en");
        } catch (IOException e) {
            System.out.println("[Nexo] could not save language: " + e);
        }
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("nexo-language.txt");
    }

    private static boolean load() {
        try {
            return Files.readString(file()).trim().equals("uz");
        } catch (IOException e) {
            return false;
        }
    }
}
