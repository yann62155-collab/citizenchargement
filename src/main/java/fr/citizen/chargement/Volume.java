package fr.citizen.chargement;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Volume de la musique, réglable à la souris pendant le chargement et gardé d'un lancement à l'autre.
 * La souris arrive du fil principal, le dessin et le son lisent la valeur depuis les leurs.
 */
final class Volume {
    private static final Logger LOG = LoggerFactory.getLogger("Citizen Chargement");
    private static final float DEFAUT = 0.6f;

    /** Emplacement du réglage à l'écran, en pixels. */
    record Zone(float icone, float taille, float debut, float fin, float milieu, float texte) {
        static Zone pour(float l, float h) {
            float taille = h * 0.045f;
            float milieu = Math.round(h * 0.895f) + Math.max(8f, h * 0.016f) / 2f;
            float icone = l * 0.775f;
            float texte = l * 0.975f - h * 0.075f;
            return new Zone(icone, taille, icone + taille * 1.45f, texte - taille * 0.45f, milieu, texte);
        }

        boolean surIcone(float x, float y) {
            return x >= icone - taille * 0.2f && x <= icone + taille * 1.15f && Math.abs(y - milieu) <= taille * 0.8f;
        }

        boolean surCurseur(float x, float y) {
            return x > icone + taille * 1.15f && x <= fin + taille * 0.35f && Math.abs(y - milieu) <= taille * 0.8f;
        }

        float valeur(float x) {
            return Math.clamp((x - debut) / (fin - debut), 0f, 1f);
        }
    }

    private final Path fichier = FMLPaths.CONFIGDIR.get().resolve("citizenchargement.properties");
    private volatile float valeur;
    private volatile boolean survol;
    private float avantMuet;
    private boolean appuye;
    private boolean glisse;

    Volume(Properties mod) {
        Float choisi = pourcentage(lireChoix().getProperty("volume"));
        Float duMod = pourcentage(mod.getProperty("volume"));
        valeur = choisi != null ? choisi : (duMod != null ? duMod : DEFAUT) * volumeMinecraft();
        avantMuet = valeur > 0f ? valeur : DEFAUT;
    }

    float valeur() {
        return valeur;
    }

    int pourcent() {
        return Math.round(valeur * 100f);
    }

    boolean enAvant() {
        return survol;
    }

    /** État de la souris, en pixels de l'image affichée. */
    void souris(float x, float y, boolean bouton, float l, float h) {
        Zone zone = Zone.pour(l, h);
        boolean clic = bouton && !appuye;
        boolean relache = !bouton && appuye;
        appuye = bouton;
        if (clic && zone.surIcone(x, y)) {
            basculerMuet();
            enregistrer();
        } else if (clic && zone.surCurseur(x, y)) {
            glisse = true;
        }
        if (glisse) {
            if (bouton) valeur = Math.round(zone.valeur(x) * 100f) / 100f;
            if (relache) {
                glisse = false;
                if (valeur > 0f) avantMuet = valeur;
                enregistrer();
            }
        }
        survol = glisse || zone.surIcone(x, y) || zone.surCurseur(x, y);
    }

    private void basculerMuet() {
        if (valeur > 0f) {
            avantMuet = valeur;
            valeur = 0f;
        } else {
            valeur = avantMuet;
        }
    }

    /** Le jeu a fini de charger : garde le choix même si le bouton était encore enfoncé. */
    void terminer() {
        if (glisse) enregistrer();
        glisse = false;
    }

    private void enregistrer() {
        try {
            Files.writeString(fichier, "volume=" + pourcent() + "\n");
            LOG.info("Volume de la musique : {} %", pourcent());
        } catch (IOException e) {
            LOG.warn("Volume non enregistre : {}", e.toString());
        }
    }

    private Properties lireChoix() {
        Properties p = new Properties();
        if (Files.isRegularFile(fichier)) {
            try (Reader lecteur = Files.newBufferedReader(fichier)) {
                p.load(lecteur);
            } catch (IOException | IllegalArgumentException ignore) {
                // fichier illisible : volume du mod
            }
        }
        return p;
    }

    private static Float pourcentage(String texte) {
        if (texte == null) return null;
        try {
            float v = Float.parseFloat(texte.trim()) / 100f;
            return Float.isNaN(v) ? null : Math.clamp(v, 0f, 1f);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Volume principal choisi dans les options de Minecraft. */
    private static float volumeMinecraft() {
        Path options = FMLPaths.GAMEDIR.get().resolve("options.txt");
        try {
            for (String ligne : Files.readAllLines(options)) {
                if (ligne.startsWith("soundCategory_master:")) {
                    return Math.clamp(Float.parseFloat(ligne.substring(ligne.indexOf(':') + 1)), 0f, 1f);
                }
            }
        } catch (IOException | NumberFormatException ignore) {
            // premier lancement : pas encore d'options
        }
        return 1f;
    }
}
