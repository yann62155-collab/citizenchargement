package fr.citizen.chargement;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.progress.ProgressMeter;
import net.neoforged.fml.loading.progress.StartupNotificationManager;

/**
 * Avancement affiché. NeoForge ne donne pas de pourcentage pendant le chargement des mods :
 * cette partie est estimée d'après la durée du lancement précédent.
 */
final class Progression {
    private static final float PART_MODS = 0.6f;
    private static final float DUREE_DEFAUT = 40f;

    private final Path fichier = FMLPaths.CONFIGDIR.get().resolve("citizenchargement-duree.txt");
    private final long depart = System.nanoTime();
    private final float dureePrevue = lire();
    private float affichee;
    private boolean modsTermines;

    float valeur() {
        float secondes = (System.nanoTime() - depart) / 1e9f;
        float cible = estimation(secondes, dureePrevue);
        for (ProgressMeter m : StartupNotificationManager.getCurrentProgress()) {
            if (m.steps() > 0 && "Minecraft Progress".equals(m.name())) {
                if (!modsTermines) {
                    modsTermines = true;
                    ecrire(secondes);
                }
                cible = PART_MODS + (1f - PART_MODS) * m.progress();
            }
        }
        affichee += (Math.max(cible, affichee) - affichee) * 0.12f;
        return Math.min(1f, affichee);
    }

    static float estimation(float secondes, float prevue) {
        float x = secondes / prevue;
        return PART_MODS * (x < 0.8f ? x : 1f - 0.2f * (float) Math.exp(-(x - 0.8f) * 5f));
    }

    private float lire() {
        try {
            return Math.clamp(Float.parseFloat(Files.readString(fichier).trim()), 3f, 900f);
        } catch (IOException | NumberFormatException e) {
            return DUREE_DEFAUT;
        }
    }

    private void ecrire(float secondes) {
        try {
            Files.writeString(fichier, Float.toString(secondes));
        } catch (IOException ignore) {
            // sans importance : la prochaine estimation sera moins précise
        }
    }
}
