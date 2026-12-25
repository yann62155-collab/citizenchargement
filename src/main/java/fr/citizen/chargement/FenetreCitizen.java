package fr.citizen.chargement;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL32C.*;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.neoforged.fml.earlydisplay.ColourScheme;
import net.neoforged.fml.earlydisplay.DisplayWindow;
import net.neoforged.fml.earlydisplay.EarlyFramebuffer;
import net.neoforged.fml.earlydisplay.RenderElement;
import net.neoforged.fml.loading.FMLConfig;
import org.lwjgl.system.Callback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fenêtre de démarrage de NeoForge, avec la vidéo Citizen à la place du renard et du logo.
 * En cas de problème, l'écran d'origine reste en place et le jeu se lance normalement.
 */
public final class FenetreCitizen extends DisplayWindow {
    private static final Logger LOG = LoggerFactory.getLogger("Citizen Chargement");
    private static final int INTERVALLE_MS = 16;

    private final Object verrou = new Object();
    private boolean remiseAuJeu;
    private volatile Decor decor;
    private Interne interne;
    private long fenetre;
    private Method ecranDeChargement;
    private Properties reglages;
    private Volume volume;
    private double sourisX;
    private double sourisY;
    private boolean sourisAppuyee;

    @Override
    public String name() {
        return Amorce.NOM;
    }

    @Override
    public Runnable initialize(String[] arguments) {
        // Remis par défaut tout de suite : retirer le mod ne laisse aucune trace dans la config.
        FMLConfig.updateConfig(FMLConfig.ConfigValue.EARLY_WINDOW_PROVIDER, "fmlearlywindow");
        return super.initialize(arguments);
    }

    @Override
    public void initWindow(String versionMinecraft) {
        super.initWindow(versionMinecraft);
        try {
            interne = new Interne(this);
            fenetre = interne.<Long>lire("window");
            glfwSetWindowTitle(fenetre, "Citizen");
            reglages = Fichiers.proprietes("reglages.properties");
            volume = new Volume(reglages);
            glfwSetCursorPosCallback(fenetre, this::sourisDeplacee);
            glfwSetMouseButtonCallback(fenetre, this::sourisCliquee);
        } catch (ReflectiveOperationException | IOException | RuntimeException e) {
            interne = null;
            LOG.error("Fenêtre NeoForge inattendue, écran d'origine conservé", e);
        }
    }

    @Override
    public Runnable start(String versionMinecraft, String versionNeoForge) {
        Runnable tic = super.start(versionMinecraft, versionNeoForge);
        if (interne == null) return tic;
        try {
            ScheduledExecutorService fil = interne.lire("renderScheduler");
            Future<?> origine = interne.lire("initializationFuture");
            // Passe juste après l'initialisation de NeoForge, sur le même fil.
            interne.ecrire("initializationFuture", fil.schedule(() -> {
                verifier(origine);
                installer(fil);
            }, 2, TimeUnit.MILLISECONDS));
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.error("Vidéo non installée, écran d'origine conservé", e);
        }
        return tic;
    }

    private static void verifier(Future<?> origine) {
        try {
            origine.get();
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void installer(ScheduledExecutorService fil) {
        glfwMakeContextCurrent(fenetre);
        try {
            Decor nouveau = new Decor(reglages, volume);
            interne.ecrire("colourScheme", ColourScheme.BLACK);
            ajusterSurface(interne.<Integer>lire("fbWidth"), interne.<Integer>lire("fbHeight"));
            interne.ecrire("elements", new Scene(nouveau));
            nouveau.demarrer();
            decor = nouveau;
            interne.<Future<?>>lire("windowTick").cancel(false);
            interne.ecrire("windowTick",
                    fil.scheduleWithFixedDelay(this::tic, 0, INTERVALLE_MS, TimeUnit.MILLISECONDS));
            LOG.info("Vidéo de chargement prête ({} images)", nouveau.nombreImages());
        } catch (Throwable e) {
            LOG.error("Vidéo non installée, écran d'origine conservé", e);
        } finally {
            glfwMakeContextCurrent(0);
        }
    }

    /** Une image de la vidéo, tant que la fenêtre n'a pas été remise à Minecraft. */
    private void tic() {
        synchronized (verrou) {
            if (remiseAuJeu) return;
            try {
                int l = interne.<Integer>lire("fbWidth");
                int h = interne.<Integer>lire("fbHeight");
                if (tailleDifferente(l, h)) {
                    glfwMakeContextCurrent(fenetre);
                    ajusterSurface(l, h);
                    glfwMakeContextCurrent(0);
                }
                interne.dessinerImage();
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.error("Image de chargement ignorée", e);
            }
        }
    }

    private boolean tailleDifferente(int l, int h) {
        return l > 0 && h > 0 && (context().width() != l || context().height() != h);
    }

    /** Surface de dessin à la taille exacte de la fenêtre, pour une vidéo nette. */
    private void ajusterSurface(int l, int h) throws ReflectiveOperationException {
        RenderElement.DisplayContext c = context();
        var ctx = new RenderElement.DisplayContext(l, h, 1, c.elementShader(), ColourScheme.BLACK, c.performance());
        int tampon = glGetInteger(GL_FRAMEBUFFER_BINDING);
        int unite = glGetInteger(GL_ACTIVE_TEXTURE);
        glActiveTexture(GL_TEXTURE0);
        int texture = glGetInteger(GL_TEXTURE_BINDING_2D);

        EarlyFramebuffer ancienne = interne.lire("framebuffer");
        interne.ecrire("framebuffer", interne.nouvelleSurface(ctx));
        interne.ecrire("context", ctx);

        glBindTexture(GL_TEXTURE_2D, texture);
        glActiveTexture(unite);
        glBindFramebuffer(GL_FRAMEBUFFER, tampon);
        ancienne.close();
    }

    @Override
    public long setupMinecraftWindow(IntSupplier l, IntSupplier h, Supplier<String> titre, LongSupplier ecran) {
        synchronized (verrou) {
            remiseAuJeu = true;
        }
        long resultat = super.setupMinecraftWindow(l, h, titre, ecran);
        if (volume != null) {
            // Minecraft installe ses propres écouteurs : la souris est ensuite lue à chaque image.
            liberer(glfwSetCursorPosCallback(fenetre, null));
            liberer(glfwSetMouseButtonCallback(fenetre, null));
            glfwSetInputMode(fenetre, GLFW_STICKY_MOUSE_BUTTONS, GLFW_TRUE);
        }
        return resultat;
    }

    private static void liberer(Callback ecouteur) {
        if (ecouteur != null) ecouteur.free();
    }

    private void sourisDeplacee(long f, double x, double y) {
        sourisX = x;
        sourisY = y;
        transmettreSouris();
    }

    private void sourisCliquee(long f, int bouton, int action, int touches) {
        if (bouton != GLFW_MOUSE_BUTTON_LEFT) return;
        sourisAppuyee = action != GLFW_RELEASE;
        transmettreSouris();
    }

    private void lireSouris() {
        double[] x = new double[1];
        double[] y = new double[1];
        glfwGetCursorPos(fenetre, x, y);
        sourisX = x[0];
        sourisY = y[0];
        sourisAppuyee = glfwGetMouseButton(fenetre, GLFW_MOUSE_BUTTON_LEFT) == GLFW_PRESS;
        transmettreSouris();
    }

    /** Convertit la position en pixels d'image : les deux diffèrent sur un écran à forte densité. */
    private void transmettreSouris() {
        if (decor == null) return;
        int[] l = new int[1];
        int[] h = new int[1];
        int[] imageL = new int[1];
        int[] imageH = new int[1];
        glfwGetWindowSize(fenetre, l, h);
        glfwGetFramebufferSize(fenetre, imageL, imageH);
        if (l[0] <= 0 || h[0] <= 0) return;
        volume.souris((float) (sourisX * imageL[0] / l[0]), (float) (sourisY * imageH[0] / h[0]),
                sourisAppuyee, imageL[0], imageH[0]);
    }

    @Override
    public void periodicTick() {
        super.periodicTick();
        if (remiseAuJeu && decor != null) lireSouris();
    }

    @Override
    public void render(int alpha) {
        if (decor != null) {
            lireSouris();
            int[] l = new int[1];
            int[] h = new int[1];
            glfwGetFramebufferSize(fenetre, l, h);
            try {
                if (tailleDifferente(l[0], h[0])) ajusterSurface(l[0], h[0]);
            } catch (ReflectiveOperationException e) {
                LOG.error("Taille de la vidéo non ajustée", e);
            }
        }
        super.render(alpha);
    }

    @Override
    public void addMojangTexture(int texture) {
        if (decor == null) super.addMojangTexture(texture);
    }

    // NeoForge ne peut ouvrir l'accès que pour son propre module : la sous-classe le fait elle-même.
    @Override
    public void updateModuleReads(ModuleLayer couche) {
        Module neoforge = couche.findModule("neoforge").orElseThrow();
        FenetreCitizen.class.getModule().addReads(neoforge);
        Class<?> classe = Class.forName(neoforge, "net.neoforged.neoforge.client.loading.NeoForgeLoadingOverlay");
        for (Method m : classe.getMethods()) {
            if (m.getName().equals("newInstance")) ecranDeChargement = m;
        }
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> Supplier<T> loadingOverlay(Supplier<?> mc, Supplier<?> rechargement, Consumer<Optional<Throwable>> erreur, boolean fondu) {
        try {
            return (Supplier<T>) ecranDeChargement.invoke(null, mc, rechargement, erreur, this);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Écran de chargement NeoForge introuvable", e);
        }
    }

    @Override
    public void close() {
        super.close();
        Decor d = decor;
        decor = null;
        if (d != null) {
            glfwSetInputMode(fenetre, GLFW_STICKY_MOUSE_BUTTONS, GLFW_FALSE);
            volume.terminer();
            d.fermer();
        }
    }

    /** NeoForge parcourt cette liste à chaque image : on y dessine la vidéo à la place de ses éléments. */
    private final class Scene extends ArrayList<RenderElement> {
        private final transient Decor decor;

        Scene(Decor decor) {
            this.decor = decor;
        }

        @Override
        public boolean removeIf(Predicate<? super RenderElement> filtre) {
            decor.dessiner(context());
            return false;
        }
    }
}
