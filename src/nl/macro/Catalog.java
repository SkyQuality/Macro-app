package nl.macro;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Alle beschikbare triggers, voorwaarden en acties.
 * Nieuwe mogelijkheid toevoegen = hier een Def toevoegen + afhandeling in Engine (trigger/voorwaarde) of Actions (actie).
 */
public final class Catalog {
    public static final int TEXT = 0, NUMBER = 1, CHOICE = 2, BT_DEVICE = 3, APP = 4, TIME = 5, DAYS = 6, SSID = 7, LOCATION = 8, NFC = 9;
    public static final String TRIGGER = "trigger", CONDITION = "condition", ACTION = "action";

    public static final class Field {
        public final String key, label, def;
        public final int kind;
        public final String[] values, labels;

        Field(int kind, String key, String label, String def, String[] values, String[] labels) {
            this.kind = kind; this.key = key; this.label = label; this.def = def; this.values = values; this.labels = labels;
        }
    }

    public static final class Def {
        public final String kind, type, group, title, sub;
        public final Field[] fields;

        Def(String kind, String type, String group, String title, String sub, Field... fields) {
            this.kind = kind; this.type = type; this.group = group; this.title = title; this.sub = sub; this.fields = fields;
        }
    }

    static Field text(String k, String l) { return new Field(TEXT, k, l, "", null, null); }
    static Field num(String k, String l, String d) { return new Field(NUMBER, k, l, d, null, null); }
    static Field choice(String k, String l, String[] v, String[] lb) { return new Field(CHOICE, k, l, v[0], v, lb); }
    static Field f(int kind, String k, String l, String d) { return new Field(kind, k, l, d, null, null); }
    static String[] a(String... s) { return s; }

    public static final List<Def> ALL = new ArrayList<>();

    static {
        // ---------- TRIGGERS ----------
        add(new Def(TRIGGER, "bt_connected", "Bluetooth", "Apparaat verbonden", "Kies een gekoppeld apparaat, bijv. je auto",
                f(BT_DEVICE, "device", "Apparaat", "")));
        add(new Def(TRIGGER, "bt_disconnected", "Bluetooth", "Apparaat ontkoppeld", "Optioneel: pas na X minuten",
                f(BT_DEVICE, "device", "Apparaat", ""), num("delay", "Wachten (minuten, 0 = direct)", "0")));
        add(new Def(TRIGGER, "bt_state", "Bluetooth", "Bluetooth aan- of uitgezet", "Reageert op de schakelaar",
                choice("state", "Wanneer", a("on", "off"), a("Aangezet", "Uitgezet"))));
        add(new Def(TRIGGER, "headset", "Bluetooth", "Oortjes of koptelefoon", "Bedraad, USB of Bluetooth-audio",
                choice("state", "Wanneer", a("connected", "disconnected"), a("Verbonden", "Losgekoppeld"))));
        add(new Def(TRIGGER, "wifi", "Wifi en locatie", "Wifi verbonden / verbroken", "Met netwerk X, bijv. thuis",
                choice("state", "Wanneer", a("connected", "disconnected"), a("Verbonden", "Verbroken")),
                f(SSID, "ssid", "Netwerknaam (leeg = elk netwerk)", "")));
        add(new Def(TRIGGER, "location", "Wifi en locatie", "Locatie binnen / buiten gebied", "Punt plus straal in meters",
                f(LOCATION, "loc", "Locatie", ""), num("radius", "Straal (meter)", "200"),
                choice("dir", "Wanneer", a("enter", "exit"), a("Gebied binnenkomen", "Gebied verlaten"))));
        add(new Def(TRIGGER, "time", "Tijd", "Tijdstip", "Bijv. elke werkdag om 23:00",
                f(TIME, "time", "Tijd", "23:00"), f(DAYS, "days", "Dagen", "1234567")));
        add(new Def(TRIGGER, "charging", "Telefoon", "Opladen gestart / gestopt", "Lader in of uit",
                choice("state", "Wanneer", a("start", "stop"), a("Opladen gestart", "Opladen gestopt"))));
        add(new Def(TRIGGER, "battery_low", "Telefoon", "Accu onder X%", "Eén keer per daling",
                num("pct", "Percentage", "20")));
        add(new Def(TRIGGER, "screen", "Telefoon", "Scherm aan / uit / ontgrendeld", "Reageert op het scherm",
                choice("state", "Wanneer", a("on", "off", "unlocked"), a("Scherm aan", "Scherm uit", "Ontgrendeld")),
                num("delay", "Bij scherm uit: pas na X seconden (0 = direct)", "0")));
        add(new Def(TRIGGER, "boot", "Telefoon", "Opstarten voltooid", "Na herstart van de telefoon"));
        add(new Def(TRIGGER, "call", "Telefoon", "Inkomend gesprek", "Als de telefoon overgaat"));
        add(new Def(TRIGGER, "notification", "Telefoon", "Melding van app ontvangen", "Optioneel: tekst bevat …",
                f(APP, "app", "App", ""), text("contains", "Tekst bevat (optioneel)")));
        add(new Def(TRIGGER, "nfc", "Handmatig", "NFC-sticker gescand", "Koppel een sticker aan de macro",
                f(NFC, "tag", "Sticker", "")));
        add(new Def(TRIGGER, "manual", "Handmatig", "Tegel, widget of snelkoppeling", "Start de macro met één tik"));

        // ---------- VOORWAARDEN ----------
        add(new Def(CONDITION, "c_bt", "Verbindingen", "Bluetooth staat aan / uit", "",
                choice("state", "Bluetooth", a("on", "off"), a("Staat aan", "Staat uit"))));
        add(new Def(CONDITION, "c_bt_device", "Verbindingen", "Bluetooth-apparaat verbonden", "",
                f(BT_DEVICE, "device", "Apparaat", ""),
                choice("state", "Status", a("yes", "no"), a("Verbonden", "Niet verbonden"))));
        add(new Def(CONDITION, "c_wifi", "Verbindingen", "Verbonden met wifi", "",
                f(SSID, "ssid", "Netwerknaam (leeg = elk netwerk)", ""),
                choice("state", "Status", a("yes", "no"), a("Verbonden", "Niet verbonden"))));
        add(new Def(CONDITION, "c_charging", "Telefoon", "Aan de lader", "",
                choice("state", "Status", a("yes", "no"), a("Aan de lader", "Niet aan de lader"))));
        add(new Def(CONDITION, "c_battery", "Telefoon", "Accuniveau", "",
                choice("op", "Accu", a("below", "above"), a("Onder", "Boven")), num("pct", "Percentage", "50")));
        add(new Def(CONDITION, "c_screen", "Telefoon", "Scherm staat aan / uit", "",
                choice("state", "Scherm", a("yes", "no"), a("Aan", "Uit"))));
        add(new Def(CONDITION, "c_dnd", "Telefoon", "Niet storen staat aan / uit", "",
                choice("state", "Niet storen", a("no", "yes"), a("Uit", "Aan"))));
        add(new Def(CONDITION, "c_time", "Tijd", "Tussen twee tijden", "",
                f(TIME, "from", "Van", "22:00"), f(TIME, "to", "Tot", "07:00")));

        // ---------- ACTIES ----------
        add(new Def(ACTION, "a_bt", "Verbindingen", "Bluetooth aan / uit / wisselen", "Direct, zonder hulpapp",
                choice("state", "Bluetooth", a("off", "on", "toggle"), a("Uit", "Aan", "Wisselen"))));
        add(new Def(ACTION, "a_wifi", "Verbindingen", "Wifi aan / uit / wisselen", "Direct, zonder hulpapp",
                choice("state", "Wifi", a("off", "on", "toggle"), a("Uit", "Aan", "Wisselen"))));
        add(new Def(ACTION, "a_app", "Apps en media", "App openen", "Kies uit je geïnstalleerde apps",
                f(APP, "app", "App", "")));
        add(new Def(ACTION, "a_close", "Apps en media", "App sluiten", "Naar startscherm en app op de achtergrond stoppen",
                f(APP, "app", "App", "")));
        add(new Def(ACTION, "a_forcestop", "Apps en media", "App geforceerd stoppen", "Via toegankelijkheid (zie Instellen)",
                f(APP, "app", "App", "")));
        add(new Def(ACTION, "a_media", "Apps en media", "Media bedienen", "Afspelen, pauzeren, volgende, vorige",
                choice("key", "Knop", a("playpause", "play", "pause", "next", "previous"),
                        a("Afspelen / pauzeren", "Afspelen", "Pauzeren", "Volgende", "Vorige"))));
        add(new Def(ACTION, "a_volume", "Geluid en scherm", "Volume instellen", "Media, meldingen, beltoon of wekker",
                choice("stream", "Welk volume", a("music", "notification", "ring", "alarm"), a("Media", "Meldingen", "Beltoon", "Wekker")),
                num("pct", "Volume (%)", "70"),
                choice("skipdnd", "Als Niet storen aan staat", a("yes", "no"), a("Overslaan", "Toch instellen"))));
        add(new Def(ACTION, "a_dnd", "Geluid en scherm", "Niet storen aan / uit", "Na eenmalige toestemming",
                choice("mode", "Niet storen", a("priority", "none", "off"), a("Aan: alleen prioriteit", "Aan: totale stilte", "Uit"))));
        add(new Def(ACTION, "a_ringer", "Geluid en scherm", "Beltoon: normaal / trillen", "Wisselt de belmodus",
                choice("mode", "Belmodus", a("normal", "vibrate"), a("Normaal", "Trillen"))));
        add(new Def(ACTION, "a_brightness", "Geluid en scherm", "Helderheid instellen", "Percentage of automatisch",
                choice("mode", "Modus", a("manual", "auto"), a("Vast percentage", "Automatisch")), num("pct", "Helderheid (%)", "50")));
        add(new Def(ACTION, "a_timeout", "Geluid en scherm", "Scherm-timeout instellen", "Bijv. 2 minuten",
                num("sec", "Seconden", "120")));
        add(new Def(ACTION, "a_torch", "Geluid en scherm", "Zaklamp aan / uit", "Flitser als lamp",
                choice("state", "Zaklamp", a("on", "off", "toggle"), a("Aan", "Uit", "Wisselen"))));
        add(new Def(ACTION, "a_notify", "Berichten", "Melding tonen", "Eigen tekst", text("text", "Tekst")));
        add(new Def(ACTION, "a_speak", "Berichten", "Tekst uitspreken", "Bijv. \"Accu bijna leeg\"", text("text", "Tekst")));
        add(new Def(ACTION, "a_sms", "Berichten", "Sms sturen", "Naar een nummer, eigen tekst",
                text("number", "Telefoonnummer"), text("text", "Bericht")));
        add(new Def(ACTION, "a_http", "Berichten", "HTTP-verzoek (webhook)", "GET of POST, bijv. Home Assistant",
                choice("method", "Methode", a("GET", "POST"), a("GET", "POST")), text("url", "URL"),
                text("body", "Body (optioneel, bij POST)")));
        add(new Def(ACTION, "a_wait", "Overig", "Wachten", "Seconden of minuten", num("sec", "Seconden", "10")));
    }

    static void add(Def d) { ALL.add(d); }

    public static Def get(String type) {
        for (Def d : ALL) if (d.type.equals(type)) return d;
        return null;
    }

    public static List<Def> of(String kind) {
        List<Def> r = new ArrayList<>();
        for (Def d : ALL) if (d.kind.equals(kind)) r.add(d);
        return r;
    }

    public static String choiceLabel(Def d, String key, String val) {
        for (Field f : d.fields) {
            if (f.key.equals(key) && f.values != null) {
                for (int i = 0; i < f.values.length; i++) if (f.values[i].equals(val)) return f.labels[i];
            }
        }
        return val;
    }

    static String or(String s, String alt) { return s == null || s.isEmpty() ? alt : s; }

    static String days(String d) {
        if (d == null || d.isEmpty() || d.length() == 7) return "elke dag";
        if (d.equals("12345")) return "werkdagen";
        if (d.equals("67")) return "weekend";
        String[] n = {"ma", "di", "wo", "do", "vr", "za", "zo"};
        StringBuilder sb = new StringBuilder();
        for (char ch : d.toCharArray()) {
            int i = ch - '1';
            if (i >= 0 && i < 7) { if (sb.length() > 0) sb.append(", "); sb.append(n[i]); }
        }
        return sb.toString();
    }

    /** Korte titel van een item, bijv. "Apparaat verbonden". */
    public static String title(JSONObject it) {
        Def d = get(it.optString("type"));
        return d == null ? it.optString("type") : d.title;
    }

    /** Detailregel van een item, bijv. "Auto". */
    public static String detail(JSONObject it) {
        String t = it.optString("type");
        Def d = get(t);
        if (d == null) return "";
        switch (t) {
            case "bt_connected":
                return or(it.optString("deviceName"), "Elk apparaat");
            case "bt_disconnected": {
                String s = or(it.optString("deviceName"), "Elk apparaat");
                int dl = parseInt(it.optString("delay"), 0);
                return dl > 0 ? s + " · na " + dl + " min" : s;
            }
            case "wifi":
                return choiceLabel(d, "state", it.optString("state")) + " · " + or(it.optString("ssid"), "elk netwerk");
            case "location":
                return choiceLabel(d, "dir", it.optString("dir")) + " · " + it.optString("radius") + " m";
            case "time":
                return it.optString("time") + " · " + days(it.optString("days"));
            case "screen": {
                String s = choiceLabel(d, "state", it.optString("state"));
                int dl = parseInt(it.optString("delay"), 0);
                return "off".equals(it.optString("state")) && dl > 0 ? s + " · na " + dl + " sec" : s;
            }
            case "battery_low":
                return "Onder " + it.optString("pct") + "%";
            case "notification": {
                String s = or(it.optString("appName"), "Elke app");
                String c = it.optString("contains");
                return c.isEmpty() ? s : s + " · bevat \"" + c + "\"";
            }
            case "nfc":
                return it.optString("tag").isEmpty() ? "Nog geen sticker gekoppeld" : "Sticker " + it.optString("tag");
            case "boot": case "call": case "manual":
                return d.sub;
            case "c_bt_device":
                return or(it.optString("deviceName"), "Elk apparaat") + " · " + choiceLabel(d, "state", it.optString("state"));
            case "c_wifi":
                return or(it.optString("ssid"), "Elk netwerk") + " · " + choiceLabel(d, "state", it.optString("state"));
            case "c_battery":
                return choiceLabel(d, "op", it.optString("op")) + " " + it.optString("pct") + "%";
            case "c_time":
                return it.optString("from") + " – " + it.optString("to");
            case "a_app": case "a_close": case "a_forcestop":
                return or(it.optString("appName"), "Nog geen app gekozen");
            case "a_volume": {
                String st = it.optString("stream");
                String s = choiceLabel(d, "stream", st.isEmpty() ? "music" : st) + " " + it.optString("pct") + "%";
                return "no".equals(it.optString("skipdnd")) ? s : s + " · niet bij Niet storen";
            }
            case "c_screen": case "c_dnd":
                return choiceLabel(d, "state", it.optString("state"));
            case "a_brightness":
                return "auto".equals(it.optString("mode")) ? "Automatisch" : it.optString("pct") + "%";
            case "a_timeout": case "a_wait":
                return it.optString("sec") + " seconden";
            case "a_notify": case "a_speak":
                return "\"" + it.optString("text") + "\"";
            case "a_sms":
                return it.optString("number") + " · \"" + it.optString("text") + "\"";
            case "a_http":
                return it.optString("method") + " " + it.optString("url");
            default:
                for (Field f : d.fields) {
                    if (f.kind == CHOICE) return choiceLabel(d, f.key, it.optString(f.key));
                }
                return "";
        }
    }

    public static String oneLine(JSONObject it) {
        String det = detail(it);
        return det.isEmpty() ? title(it) : title(it) + ": " + det;
    }

    /** Samenvatting voor de lijst op het hoofdscherm. */
    public static String summary(JSONObject m) {
        JSONArray tr = m.optJSONArray("triggers"), ac = m.optJSONArray("actions");
        StringBuilder sb = new StringBuilder();
        if (tr != null && tr.length() > 0) {
            sb.append(oneLine(tr.optJSONObject(0)));
            if (tr.length() > 1) sb.append(" (+").append(tr.length() - 1).append(")");
        } else sb.append("Geen trigger");
        sb.append("  →  ");
        if (ac != null && ac.length() > 0) {
            sb.append(oneLine(ac.optJSONObject(0)));
            if (ac.length() > 1) sb.append(" (+").append(ac.length() - 1).append(")");
        } else sb.append("Geen actie");
        return sb.toString();
    }

    public static int parseInt(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    public static double parseDouble(String s, double def) {
        try { return Double.parseDouble(s.trim().replace(',', '.')); } catch (Exception e) { return def; }
    }
}
