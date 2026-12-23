package fr.citizen.chargement;

import java.nio.ByteBuffer;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import net.neoforged.fml.loading.FMLPaths;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.libc.LibCStdlib;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Joue le son de la vidéo en boucle, sans passer par le moteur audio du jeu. */
final class Son implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger("Citizen Chargement");
    private static final int BLOC = 1024;
    private static final float FONDU_SECONDES = 1.2f;

    private final float volume;
    private volatile boolean arret;

    Son(float volume) {
        this.volume = volume * volumeJoueur();
    }

    void demarrer() {
        if (volume <= 0.001f || Fichiers.class.getResource("/citizenchargement/son.ogg") == null) return;
        Thread fil = new Thread(this::jouer, "Citizen Chargement - son");
        fil.setDaemon(true);
        fil.start();
    }

    private void jouer() {
        ByteBuffer ogg = null;
        ShortBuffer pcm = null;
        try {
            ogg = Fichiers.natif("son.ogg");
            int[] canaux = new int[1];
            int[] frequence = new int[1];
            pcm = decoder(ogg, canaux, frequence);
            if (pcm == null) return;
            lire(pcm, canaux[0], frequence[0]);
        } catch (Throwable e) {
            LOG.warn("Son de la vidéo indisponible : {}", e.toString());
        } finally {
            if (pcm != null) LibCStdlib.free(pcm);
            if (ogg != null) MemoryUtil.memFree(ogg);
        }
    }

    private static ShortBuffer decoder(ByteBuffer ogg, int[] canaux, int[] frequence) {
        var c = MemoryUtil.memAllocInt(1);
        var f = MemoryUtil.memAllocInt(1);
        try {
            ShortBuffer pcm = STBVorbis.stb_vorbis_decode_memory(ogg, c, f);
            canaux[0] = c.get(0);
            frequence[0] = f.get(0);
            return pcm;
        } finally {
            MemoryUtil.memFree(c);
            MemoryUtil.memFree(f);
        }
    }

    private void lire(ShortBuffer pcm, int canaux, int frequence) throws Exception {
        AudioFormat format = new AudioFormat(frequence, 16, canaux, true, false);
        try (SourceDataLine ligne = AudioSystem.getSourceDataLine(format)) {
            ligne.open(format, frequence / 5 * canaux * 2);
            ligne.start();
            int total = pcm.limit() / canaux;
            byte[] bloc = new byte[BLOC * canaux * 2];
            float gain = 0f;
            float pas = 1f / (frequence * FONDU_SECONDES);
            int trame = 0;
            while (total > 0) {
                for (int i = 0, o = 0; i < BLOC; i++) {
                    gain = arret ? Math.max(0f, gain - pas) : Math.min(1f, gain + pas);
                    for (int k = 0; k < canaux; k++) {
                        int v = (int) (pcm.get(trame * canaux + k) * gain * volume);
                        bloc[o++] = (byte) v;
                        bloc[o++] = (byte) (v >> 8);
                    }
                    if (++trame >= total) trame = 0;
                }
                ligne.write(bloc, 0, bloc.length);
                if (arret && gain <= 0f) break;
            }
            ligne.drain();
        }
    }

    /** Volume principal choisi par le joueur dans ses options. */
    private static float volumeJoueur() {
        Path options = FMLPaths.GAMEDIR.get().resolve("options.txt");
        try {
            for (String ligne : Files.readAllLines(options)) {
                if (ligne.startsWith("soundCategory_master:")) {
                    return Math.clamp(Float.parseFloat(ligne.substring(ligne.indexOf(':') + 1)), 0f, 1f);
                }
            }
        } catch (Exception ignore) {
            // premier lancement : pas encore d'options
        }
        return 1f;
    }

    @Override
    public void close() {
        arret = true;
    }
}
