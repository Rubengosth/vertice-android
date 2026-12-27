package dev.vertice.assistant;

/** Conservative checks for explicit public queries and optional local import previews. */
final class PrivacyRules {
    static boolean sensitive(String text){
        String n=Router.normalize(text);
        return n.matches(".*\\b(?:contrasena|contrasenas|password|passwd|clave privada|clave bancaria|pin de tarjeta|cvv|cvc|token de acceso|codigo de verificacion|numero de tarjeta|frase semilla|private key|seed phrase|credenciales|dni|pasaporte)\\b.*")
            ||(text!=null&&text.matches("(?s).*\\b(?:[0-9][ -]?){13,19}\\b.*"));
    }
    static boolean publicTopic(String q){
        String n=Router.normalize(q);
        if(n.length()<2||n.length()>180||sensitive(q))return false;
        // Restrict this research feature to general reference topics, not purchasing, evasion or actionable harm.
        if(n.matches(".*\\b(?:comprar|adquirir|conseguir|apostar|apuestas|casino|pornografia|porno|vape|vapeador|nicotina|drogas|cocaina|autolesion|suicidio|arma casera|explosivo casero|hackear|evadir controles|desactivar controles|bajar de peso|calorias para adelgazar)\\b.*"))return false;
        if(n.matches(".*\\b(?:mi cuenta|mis cuentas|mis fotos|mi direccion|mis contrasenas|mi dni|mi tarjeta|mis mensajes|mi colegio|mi nombre completo)\\b.*"))return false;
        return true;
    }
}
