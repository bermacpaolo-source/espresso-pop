# Il gioco (JavaScript) chiama questi metodi per nome: non vanno rinominati ne' tolti.
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
