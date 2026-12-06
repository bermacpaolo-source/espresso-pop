# Espresso Pop

Bubble shooter originale a tema caffè. Il gioco è in `app/src/main/assets/index.html`, la grafica in `app/src/main/assets/grafica/` (immagini generate con ChatGPT e Canva).

A ogni modifica su `main`, GitHub Actions ("Crea APK") costruisce l'APK e lo pubblica nella pagina Releases.

## Versione di prova
- Identificativo: `com.espressopop.game.prova`, nome "Espresso Pop Prova".
- Firmato con la chiave di prova `keystore/espresso-pop-debug.keystore` (la stessa usata per EspressoPop-0.3.1-prova.apk sul PC): così ogni APK nuovo si installa sopra il precedente.
- Questa NON è la chiave per il Play Store: per la pubblicazione servirà una chiave nuova tenuta segreta.
