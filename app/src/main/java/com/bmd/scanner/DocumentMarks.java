package com.bmd.scanner;

import java.util.Locale;
import java.util.regex.Pattern;

/** Physical checks for one document. Keep the existing persisted confirmation keys. */
enum DocumentMarks {
    NONE(false, false, ""), STAMP(true, false, "upload_stamp"),
    SIGNATURE(false, true, "upload_signature"), BOTH(true, true, "upload_signed_stamp");

    final boolean stamp, signature;
    final String key;

    DocumentMarks(boolean stamp, boolean signature, String key) {
        this.stamp = stamp;
        this.signature = signature;
        this.key = key;
    }

    static DocumentMarks of(boolean stamp, boolean signature) {
        return stamp ? (signature ? BOTH : STAMP) : (signature ? SIGNATURE : NONE);
    }

    static DocumentMarks read(String key) {
        if ("upload_stamp_optional_signature".equals(key)) return STAMP;
        for (DocumentMarks marks : values()) if (marks.key.equals(key)) return marks;
        return NONE;
    }

    boolean covers(DocumentMarks required) {
        return (!required.stamp || stamp) && (!required.signature || signature);
    }

    static DocumentMarks defaults(String type) {
        switch (type) {
            case "eur1": return BOTH;
            case "invoice": case "customer_invoice": case "nefeza": return STAMP;
            default: return NONE;
        }
    }

    static final Pattern EUR1 = Pattern.compile("\\beur\\s*\\.?\\s*1\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern STAMP_WORD = Pattern.compile("\\b(?:stempels?|gestempeld|stamps?|stamped)\\b");
    private static final Pattern SIGN_WORD = Pattern.compile("\\b(?:handtekening(?:en)?|ondertekend|ondertekenen|signatures?|signed)\\b");
    private static final Pattern SPECIAL_INVOICE = Pattern.compile("\\b(?:(?:customer|costumer|n[ae]feza)\\s+invoice|invoice\\s+n[ae]feza)\\b");

    private static boolean refersTo(String line, String type) {
        switch (type) {
            case "eur1": return EUR1.matcher(line).find();
            case "invoice": return SPECIAL_INVOICE.matcher(line).replaceAll("").matches(".*\\b(invoice|factuur)\\b.*");
            case "customer_invoice": return line.matches(".*\\b(customer|costumer)\\s+invoice\\b.*");
            case "nefeza": return line.contains("nafeza") || line.contains("nefeza");
            case "shipment": return line.matches(".*\\bshipment(?:\\s*list)?\\b.*");
            case "coc": return line.matches(".*\\bco[ac]\\b.*");
            case "awb": return line.contains("awb");
            default: return line.contains(type);
        }
    }

    private static boolean excluded(String line, Pattern word) {
        return line.matches(".*\\b(?:geen|zonder|niet|no|without|not)\\s+" + word + ".*")
            || line.matches(".*" + word + "\\s+(?:is\\s+)?(?:niet (?:nodig|vereist)|not (?:needed|required)|optional|optioneel).*");
    }

    DocumentMarks apply(String type, String instruction) {
        String line = instruction.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        if (!refersTo(line, type)) return this;
        boolean hasStamp = STAMP_WORD.matcher(line).find();
        boolean hasSignature = SIGN_WORD.matcher(line).find();
        if (!hasStamp && !hasSignature) return this;
        boolean only = line.matches(".*\\b(?:only|alleen|uitsluitend)\\b.*")
                || line.matches(".*\\(\\s*(?:" + STAMP_WORD + "|" + SIGN_WORD + ")\\s*\\)$");
        boolean noMarks = line.matches(".*\\b(?:geen|zonder|no|without)\\s+(?:" + STAMP_WORD + "|" + SIGN_WORD
                + ")\\s*(?:en|of|and|or|[+&/])\\s*(?:" + SIGN_WORD + "|" + STAMP_WORD + ").*");
        if (noMarks) return NONE;
        return of(hasStamp ? !excluded(line, STAMP_WORD) : stamp && !only,
                hasSignature ? !excluded(line, SIGN_WORD) : signature && !only);
    }
}
