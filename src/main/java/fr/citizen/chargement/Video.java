package fr.citizen.chargement;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicReference;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryUtil;

/**
 * Décode la vidéo dans son propre fil. L'image choisie suit l'horloge : si le PC est
 * occupé, des images sont sautées et la vidéo garde sa vitesse.
 */
final class Video implements AutoCloseable {
    record Image(ByteBuffer pixels, int largeur, int hauteur) {
        void liberer() {
            STBImage.stbi_image_free(pixels);
        }
    }

    private final ByteBuffer donnees;
    private final int[] bornes;
    private final double ips;
    private final AtomicReference<Image> prete = new AtomicReference<>();
    private final Thread fil;
    private volatile boolean actif = true;

    Video(double ips) throws IOException {
        this.ips = ips;
        this.donnees = Fichiers.natif("video.mjpeg");
        if (donnees == null) throw new IOException("video.mjpeg absent du mod");
        this.bornes = Decoupage.images(donnees);
        if (bornes.length == 0) {
            MemoryUtil.memFree(donnees);
            throw new IOException("video.mjpeg ne contient aucune image");
        }
        this.fil = new Thread(this::decoder, "Citizen Chargement - video");
        fil.setDaemon(true);
    }

    void demarrer() {
        fil.start();
    }

    int nombreImages() {
        return bornes.length / 2;
    }

    /** Dernière image décodée, ou null si rien de nouveau. L'appelant doit la libérer. */
    Image prendre() {
        return prete.getAndSet(null);
    }

    private void decoder() {
        long depart = System.nanoTime();
        long derniere = -1;
        int[] l = new int[1];
        int[] h = new int[1];
        int[] c = new int[1];
        try {
            while (actif) {
                long voulue = (long) ((System.nanoTime() - depart) / 1e9 * ips);
                if (voulue == derniere) {
                    Thread.sleep(4);
                    continue;
                }
                derniere = voulue;
                int i = (int) (voulue % nombreImages()) * 2;
                ByteBuffer jpeg = donnees.slice(bornes[i], bornes[i + 1] - bornes[i]);
                ByteBuffer pixels = STBImage.stbi_load_from_memory(jpeg, l, h, c, 3);
                if (pixels == null) continue;
                Image ancienne = prete.getAndSet(new Image(pixels, l[0], h[0]));
                if (ancienne != null) ancienne.liberer();
            }
        } catch (InterruptedException ignore) {
            // fermeture demandée
        } finally {
            Image reste = prete.getAndSet(null);
            if (reste != null) reste.liberer();
            MemoryUtil.memFree(donnees);
        }
    }

    @Override
    public void close() {
        actif = false;
        fil.interrupt();
    }
}
