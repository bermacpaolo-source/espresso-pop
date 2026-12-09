package com.espressopop.game;

import android.app.Activity;
import android.content.SharedPreferences;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;

import java.util.Collections;
import java.util.List;

/**
 * Acquisto unico "Togli pubblicita'" con Google Play.
 * Nel gioco non ci sono pubblicita' imposte: chi lo compra riceve i premi dei video senza guardarli.
 * Il prodotto va creato nella Play Console con questo ID.
 */
class Acquisti {
    static final String PRODOTTO = "togli_pubblicita";

    private final Activity act;
    private final Runnable cambiato;
    private final SharedPreferences pref;
    private final BillingClient client;
    private volatile ProductDetails dettagli;
    private volatile boolean pagato;
    private volatile boolean attesa;

    Acquisti(Activity act, Runnable cambiato) {
        this.act = act;
        this.cambiato = cambiato;
        this.pref = act.getSharedPreferences("acquisti", Activity.MODE_PRIVATE);
        this.pagato = pref.getBoolean("senza_pubblicita", false);
        client = BillingClient.newBuilder(act)
                .setListener((r, lista) -> {
                    if (r.getResponseCode() == BillingClient.BillingResponseCode.OK && lista != null) gestisci(lista, false);
                    else if (r.getResponseCode() == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) controlla();
                })
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                .enableAutoServiceReconnection()
                .build();
        collega();
    }

    private void collega() {
        client.startConnection(new BillingClientStateListener() {
            @Override public void onBillingSetupFinished(BillingResult r) {
                if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) return;
                cercaProdotto();
                controlla();
            }
            @Override public void onBillingServiceDisconnected() { /* si ricollega da solo */ }
        });
    }

    boolean senzaPubblicita() { return pagato; }
    boolean inAttesa() { return attesa && !pagato; }

    /** Prezzo nella valuta del giocatore (es. "2,99 €"), vuoto se il prodotto non e' disponibile. */
    String prezzo() {
        ProductDetails d = dettagli;
        if (d == null || d.getOneTimePurchaseOfferDetails() == null) return "";
        return d.getOneTimePurchaseOfferDetails().getFormattedPrice();
    }

    private void cercaProdotto() {
        QueryProductDetailsParams p = QueryProductDetailsParams.newBuilder()
                .setProductList(Collections.singletonList(QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PRODOTTO).setProductType(BillingClient.ProductType.INAPP).build()))
                .build();
        client.queryProductDetailsAsync(p, (r, risultato) -> {
            if (r.getResponseCode() == BillingClient.BillingResponseCode.OK && risultato != null
                    && !risultato.getProductDetailsList().isEmpty()) {
                dettagli = risultato.getProductDetailsList().get(0);
                cambiato.run();
            }
        });
    }

    /** Ripristina l'acquisto (nuovo telefono, reinstallazione) e conferma quelli in sospeso. */
    void controlla() {
        if (!client.isReady()) return;
        client.queryPurchasesAsync(
                QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
                (r, lista) -> { if (r.getResponseCode() == BillingClient.BillingResponseCode.OK) gestisci(lista, true); });
    }

    private void gestisci(List<Purchase> lista, boolean completa) {
        boolean trovato = false, sospeso = false;
        for (Purchase p : lista) {
            if (!p.getProducts().contains(PRODOTTO)) continue;
            if (p.getPurchaseState() == Purchase.PurchaseState.PURCHASED) {
                trovato = true;
                if (!p.isAcknowledged()) {
                    client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder()
                            .setPurchaseToken(p.getPurchaseToken()).build(), r -> {});
                }
            } else if (p.getPurchaseState() == Purchase.PurchaseState.PENDING) {
                sospeso = true;
            }
        }
        attesa = sospeso;
        // "completa" = elenco completo degli acquisti: se non c'e' (es. rimborso) si torna alla versione con video.
        if (trovato || completa) {
            pagato = trovato;
            pref.edit().putBoolean("senza_pubblicita", trovato).apply();
        }
        cambiato.run();
    }

    void compra() {
        ProductDetails d = dettagli;
        if (d == null || !client.isReady()) { cercaProdotto(); return; }
        BillingFlowParams f = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(Collections.singletonList(
                        BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build()))
                .build();
        client.launchBillingFlow(act, f);
    }

    void chiudi() { client.endConnection(); }
}
