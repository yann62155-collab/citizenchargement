package fr.citizen.chargement;

import java.nio.ByteBuffer;
import java.util.Arrays;

/** Repère les images JPEG mises bout à bout dans le fichier vidéo. */
final class Decoupage {
    private Decoupage() {}

    /** Positions {début, fin, début, fin...} de chaque image. */
    static int[] images(ByteBuffer t) {
        int[] bornes = new int[512];
        int n = 0;
        int debut = -1;
        int limite = t.limit() - 1;
        for (int i = 0; i < limite; i++) {
            if (t.get(i) != (byte) 0xFF) continue;
            int marqueur = t.get(i + 1) & 0xFF;
            if (marqueur == 0xD8 && debut < 0) {
                debut = i++;
            } else if (marqueur == 0xD9 && debut >= 0) {
                if (n + 2 > bornes.length) bornes = Arrays.copyOf(bornes, bornes.length * 2);
                bornes[n++] = debut;
                bornes[n++] = i + 2;
                debut = -1;
                i++;
            }
        }
        return Arrays.copyOf(bornes, n);
    }
}
