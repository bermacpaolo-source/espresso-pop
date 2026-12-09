package com.espressopop.game;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;


import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Video con premio (AdMob), solo quando il giocatore lo sceglie.
 * Prima chiede il consenso privacy (modulo di Google, obbligatorio in Europa).
 * Regola del gioco: se il video si blocca, il premio arriva lo stesso.
 */
class Annunci {
    interface Premio { void dai(String tag, boolean ok); }

    private final Activity act;
    private final String unitId;
    private final Runnable cambiato;
    private final Premio premio;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final AtomicBoolean avviato = new AtomicBoolean(false);
    private ConsentInformation consenso;
    private volatile RewardedAd video;
    private volatile boolean carica = false;
    private int tentativi = 0;

    Annunci(Activity act, String unitId, Runnable cambiato, Premio premio) {
        this.act = act; this.unitId = unitId; this.cambiato = cambiato; this.premio = premio;
    }

    /** Chiede il consenso (se serve) e prepara il primo video. */
    void avvia(boolean senzaPubblicita) {
        consenso = UserMessagingPlatform.getConsentInformation(act);
        ConsentRequestParameters p = new ConsentRequestParameters.Builder().build();
        consenso.requestConsentInfoUpdate(act, p,
                () -> UserMessagingPlatform.loadAndShowConsentFormIfRequired(act, err -> {
                    if (consenso.canRequestAds()) inizializza(senzaPubblicita);
                    cambiato.run();
                }),
                err -> { if (consenso.canRequestAds()) inizializza(senzaPubblicita); });
        // Se il consenso e' gia' stato dato in passato si puo' partire subito.
        if (consenso.canRequestAds()) inizializza(senzaPubblicita);
    }

    private void inizializza(boolean senzaPubblicita) {
        if (!avviato.compareAndSet(false, true)) return;
        new Thread(() -> {
            MobileAds.initialize(act, s -> {});
            if (!senzaPubblicita) h.post(this::carica);
        }).start();
    }

    boolean pronto() { return video != null; }

    private void carica() {
        if (carica || video != null || consenso == null || !consenso.canRequestAds()) return;
        carica = true;
        RewardedAd.load(act, unitId, new AdRequest.Builder().build(), new RewardedAdLoadCallback() {
            @Override public void onAdLoaded(RewardedAd ad) {
                video = ad; carica = false; tentativi = 0; cambiato.run();
            }
            @Override public void onAdFailedToLoad(LoadAdError e) {
                video = null; carica = false; cambiato.run();
                // riprova piu' tardi: 30 s, 1 min, 2 min... fino a 10 min
                long attesa = Math.min(600_000L, 30_000L << Math.min(5, tentativi++));
                h.postDelayed(Annunci.this::carica, attesa);
            }
        });
    }

    /** Mostra il video. Il premio arriva con premio.dai(tag, true/false). */
    void mostra(String tag) {
        RewardedAd ad = video;
        if (ad == null) { premio.dai(tag, false); carica(); return; }
        video = null;
        final boolean[] guadagnato = {false};
        ad.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override public void onAdDismissedFullScreenContent() {
                premio.dai(tag, guadagnato[0]); carica(); cambiato.run();
            }
            @Override public void onAdFailedToShowFullScreenContent(AdError e) {
                premio.dai(tag, true);   // il video non parte: premio dato lo stesso
                carica(); cambiato.run();
            }
        });
        ad.show(act, r -> guadagnato[0] = true);
    }

    boolean opzioniPrivacyRichieste() {
        return consenso != null && consenso.getPrivacyOptionsRequirementStatus()
                == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED;
    }

    /** Riapre il modulo di Google per cambiare le scelte sulla privacy. */
    void opzioniPrivacy() {
        UserMessagingPlatform.showPrivacyOptionsForm(act, err -> {
            if (consenso.canRequestAds()) { inizializza(false); carica(); }
            cambiato.run();
        });
    }
}
