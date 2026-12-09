/* Espresso Pop - lingue (0.7)
   I testi del gioco sono scritti in italiano. Ogni altra lingua è un file lingue/<codice>.js
   che aggiunge un dizionario "testo italiano" -> "traduzione". Per aggiungere una lingua:
   1) copia en.js in xx.js e traduci i testi a destra;
   2) aggiungi <script src="lingue/xx.js"></script> in index.html;
   3) aggiungi la lingua in EP_LANG.list qui sotto. */
window.EP_LANG = {
  list: [ {code:"it", name:"Italiano"}, {code:"en", name:"English"} ],
  dict: {},
  key: "espresso-pop-lang",
  // lingua salvata, altrimenti quella del telefono; se non è tra quelle disponibili, inglese
  pick(){
    let saved=null; try{ saved=localStorage.getItem(this.key); }catch(e){}
    if(saved && this.list.some(l=>l.code===saved)) return saved;
    const tel=((navigator.languages&&navigator.languages[0])||navigator.language||"en").toLowerCase().slice(0,2);
    return this.list.some(l=>l.code===tel) ? tel : "en";
  },
  set(code){ try{ localStorage.setItem(this.key, code); }catch(e){} },
  t(lang, s, v){
    let out = s;
    if(lang!=="it"){ const d=this.dict[lang]; if(d && Object.prototype.hasOwnProperty.call(d,s)) out=d[s]; }
    if(v) out = out.replace(/\{(\w+)\}/g, (m,k)=> k in v ? v[k] : m);
    return out;
  }
};
