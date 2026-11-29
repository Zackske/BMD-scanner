package com.bmd.scanner;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Conservative document identity extraction. A filename or picklist reference is never an Invoice number. */
final class DocumentIdentity {
    private static final String LABEL="(?:invoice|factuur|rechnung|fattura|facture|factura|fatura)";
    private static final Pattern NUMBER=Pattern.compile("(?im)^\\s*"+LABEL+"\\b[ \\t]*(?:(?:no\\.?|number|nummer|nr\\.?|n[°º]|numéro|numero)[ \\t]*[:#=\\-]?[ \\t]*|[:#=][ \\t]*|[ \\t]+)([A-Z0-9][A-Z0-9._/\\-]{0,63})[ \\t]*$");
    static List<String> invoiceNumbers(String text){
        LinkedHashSet<String> result=new LinkedHashSet<>();Matcher m=NUMBER.matcher(text);
        while(m.find()){String value=m.group(1);if(value.matches(".*[0-9].*")&&!value.matches("\\d{4}[-/]\\d{2}[-/]\\d{2}")&&!value.matches("\\d{1,2}[.,]\\d{2}"))result.add(value);}
        return new ArrayList<>(result);
    }
    static String checkedNumber(String value){
        String s=value.trim();if(s.isEmpty()||s.length()>64||s.chars().anyMatch(Character::isISOControl))throw new IllegalArgumentException("Invoice number");return s;
    }
    static String normalized(String value){return Normalizer.normalize(value,Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
    static boolean mentions(String text,String name,String code){
        String normalized=" "+normalized(text)+" ",n=normalized(name),c=normalized(code);
        String shortName=normalized(name.split("\\(",2)[0]);
        return (n.length()>=6&&normalized.contains(" "+n+" "))||(shortName.length()>=8&&shortName.contains(" ")&&normalized.contains(" "+shortName+" "))||(c.length()>=4&&Pattern.compile("(?im)^\\s*(?:customer|klant|debtor|debiteur|account)(?:\\s*(?:no\\.?|number|nummer|nr\\.?|code|id))?\\s*[:#]?\\s*"+Pattern.quote(code)+"\\s*$").matcher(text).find());
    }
}
