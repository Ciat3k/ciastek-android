package pl.ciastek;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Przygotowuje kwestię dla polskiego głosu: sprząta znaki, które czytałby jako "kropka", i zapisuje obce imiona tak, jak się je mówi. */
final class Wymowa {
    private static final Map<String, String> IMIONA = new LinkedHashMap<>();
    static {
        for (String s : ("aaron=eron;abby=abi;abigail=abigejl;adrian=adrian;aidan=ejden;aiden=ejden;alice=alis;amy=ejmi;andrew=endriu;andy=endi;angela=andżela;angelica=andżelika;angelina=andżelina;andrews=endrius;angie=endżi;annie=ani;anthony=antoni;archie=arczi;ashley=eszli;austin=ostin;"
                + "barry=bary;becky=beki;beth=bet;betty=beti;billy=bili;blake=blejk;bobby=bobi;brandon=brendon;brian=brajan;bruce=brus;bryan=brajan;caitlin=kejtlin;caleb=kejleb;cameron=kameron;carl=karl;carol=karol;caroline=karolajn;"
                + "casey=kejsi;cathy=kefi;charles=czarls;charlie=czarli;charlotte=szarlot;chase=czejs;chelsea=czelsi;chloe=kloi;chris=kris;christian=kristian;christine=kristin;christopher=kristofer;chuck=czak;claire=kler;clark=klark;"
                + "claude=klod;cody=kodi;cole=kol;colin=kolin;connor=konor;courtney=kortni;craig=krejg;crystal=kristal;cynthia=syntia;daisy=dejzi;dale=dejl;danny=deni;darren=daren;dave=dejw;david=dejwid;dean=din;debbie=debi;debra=debra;"
                + "delilah=dilajla;denise=denis;derek=derek;diane=dajan;donna=dona;doug=dag;douglas=daglas;drew=dru;duncan=dankan;dustin=dastin;dwayne=dłejn;dwight=dłajt;dylan=dylan;earl=erl;eddie=edi;edward=edłord;eileen=ajlin;elaine=elejn;"
                + "ellie=eli;emily=emili;emma=ema;eric=erik;erica=erika;erin=erin;ethan=itan;eugene=judżin;eve=iw;faith=fejt;frances=frensis;francis=frensis;frank=frenk;freddie=fredi;freddy=fredi;gabe=gejb;gary=gary;gavin=gewin;gene=dżin;"
                + "geoff=dżef;george=dżordż;gerald=dżerald;gina=dżina;ginny=dżini;glenn=glen;grace=grejs;greg=greg;gwen=głen;hailey=hejli;hannah=hana;harry=hary;harvey=harwi;hayley=hejli;heather=heder;heidi=hajdi;henry=henri;howard=hałard;"
                + "hugh=hju;ian=ijan;isaac=ajzak;ivy=ajwi;jack=dżek;jackie=dżeki;jackson=dżekson;jacob=dżejkob;jake=dżejk;james=dżejms;jamie=dżejmi;jane=dżejn;janet=dżanet;jason=dżejson;jay=dżej;jean=dżin;jeff=dżef;jeffrey=dżefri;jen=dżen;"
                + "jennifer=dżenifer;jenny=dżeni;jeremy=dżeremi;jerry=dżery;jess=dżes;jesse=dżesi;jessica=dżesika;jessie=dżesi;jill=dżil;jim=dżim;jimmy=dżimi;joan=dżołn;joe=dżoł;joel=dżoel;joey=dżoi;john=dżon;johnny=dżoni;jon=dżon;jonathan=dżonatan;"
                + "jordan=dżordan;joseph=dżozef;josh=dżosz;joshua=dżoszua;joyce=dżojs;judy=dżudi;julia=dżulia;julian=dżulian;julie=dżuli;juliet=dżuliet;justin=dżastin;karen=karen;kate=kejt;katherine=katrin;kathleen=katlin;kathy=kati;katie=kejti;"
                + "keith=kif;kelly=keli;ken=ken;kenneth=kenet;kenny=keni;kevin=kewin;kyle=kajl;kyra=kajra;larry=lary;laura=lora;lauren=loren;laurie=lori;lee=li;leon=lion;leslie=lesli;lewis=luis;lily=lili;lisa=lisa;logan=logan;louis=luis;louise=luiz;"
                + "lucas=lukas;lucy=lusi;luke=luk;lynn=lin;maggie=megi;marc=mark;maria=maria;marie=mari;marjorie=mardżori;marshall=marszal;martha=marta;marvin=marwin;mary=mery;mason=mejson;matt=met;matthew=metju;maureen=morin;max=maks;megan=megan;"
                + "melissa=melisa;meredith=meredit;michael=majkel;michelle=miszel;mickey=miki;miguel=migel;mike=majk;miles=majls;millie=mili;molly=moli;monica=monika;morgan=morgan;nancy=nensi;naomi=nejomi;natalie=natali;nate=nejt;nathan=nejtan;neal=nil;"
                + "neil=nil;nicholas=nikolas;nick=nik;nicole=nikol;nigel=najdżel;noah=noa;oliver=oliwer;olivia=oliwia;owen=ołen;paige=pejdż;patrick=patrik;patty=peti;paul=pol;paula=pola;penny=peni;perry=pery;pete=pit;peter=piter;phil=fil;philip=filip;"
                + "phoebe=fibi;quinn=kłin;rachel=rejczel;ralph=ralf;randy=rendi;raymond=rejmond;ray=rej;rebecca=rebeka;reggie=redżi;reese=ris;rhett=ret;richard=riczard;rick=rik;ricky=riki;riley=rajli;robin=robin;roger=rodżer;ronnie=roni;rose=rołz;rosie=rouzi;"
                + "ross=ros;roy=roj;russell=rasel;ruth=rut;ryan=rajan;sally=sali;samantha=samanta;sammy=semi;sarah=sara;scott=skot;sean=szon;seth=set;shane=szejn;shannon=szenon;sharon=szeron;shaun=szon;shawn=szon;sheila=szila;shelby=szelbi;shelly=szeli;"
                + "shirley=szirli;simon=sajmon;skyler=skajler;sophia=sofia;sophie=sofi;stacy=stejsi;stanley=stenli;stella=stela;stephanie=stefani;stephen=stiwen;steve=stiw;steven=stiwen;stewart=stjuart;stuart=stjuart;sue=su;susan=suzan;suzy=suzi;"
                + "tammy=tami;taylor=tejlor;terry=tery;theo=tio;theresa=teresa;thomas=tomas;tiffany=tifani;tim=tim;timothy=timoti;tina=tina;toby=tobi;todd=tod;tommy=tomi;tony=toni;tracy=trejsi;travis=trewis;trevor=trewor;tucker=taker;tyler=tajler;"
                + "vanessa=wanesa;vernon=wernon;veronica=weronika;vicky=wiki;victor=wiktor;victoria=wiktoria;vince=wins;vincent=wincent;violet=wajolet;virginia=wirdżinia;walter=łolter;wanda=wanda;warren=łoren;wayne=łejn;wendy=łendi;wesley=łesli;"
                + "will=łil;william=łiliam;willie=łili;zach=zak;zachary=zakari;zoe=zołi;cooper=kuper;geller=geler;johnson=dżonson;jones=dżołns;miller=miler;moore=mur;smith=smif;white=łajt;wilson=łilson;washington=łoszington;"
                + "youtube=jutub;brockton=brokton;boston=boston;texas=teksas;conan=konan;tug=tag;patricia=patrisza;marines=marins;orlando=orlando;bob=bob;cole's=kols;taurus=taurus;chicago=szikago;jersey=dżerzi;york=jork;hollywood=holiłud;las vegas=las wegas").split(";")) {
            int i = s.indexOf('=');
            IMIONA.put(s.substring(0, i), s.substring(i + 1));
        }
    }
    private static final String NIEPEWNE = "\u0001";
    private static final Set<String> POLSKIE = new java.util.HashSet<>(java.util.Arrays.asList("willa", "willi", "willą", "willę", "pola", "marka", "rana", "rany", "sama", "jona", "roya"));
    private static final Pattern KONCOWKA = Pattern.compile("(.{2,}?)(?:['’])?(a|owi|em|iem|u|ie|y|i|ą|ę|o|ów|ami|om|go|mu|m)");
    private static final Pattern SLOWO = Pattern.compile("\\p{L}+(?:['’]\\p{Ll}{1,4})?");

    private final Map<String, String> wlasne = new LinkedHashMap<>();        // od AI, więc dopiero po liście wyżej
    private final Map<String, String> moje = new LinkedHashMap<>();          // od użytkownika, ważniejsze niż wszystko
    private final Set<String> nieznane = new LinkedHashSet<>();

    /** zapis: "wayne=łejn;del=del" */
    Wymowa(String zapis, String uzytkownika) {
        dodaj(uzytkownika);
        moje.putAll(wlasne);
        wlasne.clear();
        dodaj(zapis);
    }

    synchronized void dodaj(String zapis) {
        for (String s : zapis.split("[;\\n]")) {
            int i = s.indexOf('=');
            if (i < 1) continue;
            String a = s.substring(0, i).trim().toLowerCase(Tekst.PL), b = s.substring(i + 1).trim().toLowerCase(Tekst.PL);
            if (a.matches("\\p{L}{2,25}") && b.matches("\\p{L}[\\p{L} ]{0,28}")) {
                wlasne.put(a, b);
                nieznane.remove(a);
            }
        }
    }

    synchronized String zapis() {
        StringBuilder o = new StringBuilder();
        int i = 0;
        for (Map.Entry<String, String> e : wlasne.entrySet()) if (i++ >= wlasne.size() - 400) o.append(e.getKey()).append('=').append(e.getValue()).append(';');
        return o.toString();
    }

    /** Imiona, o które trzeba zapytać. Każde oddaje raz. */
    synchronized List<String> doSprawdzenia() {
        List<String> l = new java.util.ArrayList<>(nieznane);
        nieznane.clear();
        return l.size() > 12 ? l.subList(0, 12) : l;
    }

    private static String znajdz(Map<String, String> skad, String male) { return skad.get(male); }

    /** Czy to imię z listy, także odmienione. */
    static boolean znane(String male) { return male.length() > 2 && imie(IMIONA, male) != null; }

    /** null, gdy nie zna tego imienia. */
    private synchronized String imie(String s) {
        for (Map<String, String> skad : java.util.Arrays.asList(moje, IMIONA, wlasne)) {
            String w = imie(skad, s.toLowerCase(Tekst.PL).replace('’', '\''));
            if (w != null) return w;
        }
        return null;
    }

    private static String imie(Map<String, String> skad, String male) {
        String w = znajdz(skad, male);
        if (w != null) return w;
        int ap = male.indexOf('\'');
        if (ap > 0) {
            w = znajdz(skad, male.substring(0, ap));
            return w == null ? null : odmien(w, male.substring(ap + 1));
        }
        Matcher m = KONCOWKA.matcher(male);
        if (!m.matches()) return male.length() > 4 && male.matches(".*[xslz]") ? znajdz(skad, male.substring(0, male.length() - 1)) : null;      // "Waynex": litera z tła
        for (int i = 1; i < 4 && i < male.length() - 1; i++) {       // "Darrena" to "Darren" i "a"
            String rdzen = male.substring(0, male.length() - i), k = male.substring(male.length() - i);
            if (rdzen.length() > 2 && k.matches("a|owi|em|iem|u|ie|y|i|ą|ę|o|ów|ami|om|go|mu|m") && (w = znajdz(skad, rdzen)) != null) return odmien(w, k);
            if (rdzen.length() > 2 && k.matches("a|owi|em|iem|ie|i|ą|ę|m") && (w = znajdz(skad, rdzen + "e")) != null) return NIEPEWNE + odmien(w, k);      // "Waynie"
        }
        String a = znajdz(skad, male.substring(0, male.length() - 1) + "a");       // "Kyrę", "Kyry"
        if (a == null && (a = znajdz(skad, male + "a")) != null) return a.endsWith("a") ? a.substring(0, a.length() - 1) + "y" : a;      // "Patrici"
        return a != null && a.endsWith("a") && male.matches(".*[ęąyio]") ? a.substring(0, a.length() - 1) + male.charAt(male.length() - 1) : null;
    }

    private static String odmien(String w, String k) {
        if (w.endsWith("i") && k.matches("i?ego|iemu|im")) return w + k.substring(k.startsWith("i") ? 1 : 0);
        if (k.equals("m") && w.matches(".*[^aeiouyąęó]")) return w + "em";       // "Waynem"
        return w + k;
    }

    /** Ostateczny tekst dla głosu. slownik może być null. */
    String przygotuj(String t, Slownik slownik) {
        t = czysc(t);
        StringBuffer o = new StringBuffer();
        Matcher m = SLOWO.matcher(t);
        while (m.find()) {
            String s = m.group();
            String w = null;
            if (Character.isUpperCase(s.charAt(0)) && s.length() > 1) {
                w = POLSKIE.contains(s.toLowerCase(Tekst.PL)) ? null : imie(s);
                if (w != null && w.startsWith(NIEPEWNE)) w = slownik != null && slownik.czeste(s.toLowerCase(Tekst.PL)) ? null : w.substring(1);      // "Jakie" to nie odmieniony Jake
                boolean poczatek = t.substring(0, m.start()).matches("(?s).*[.?!…:-]\\s*|\\s*");
                String rdzen = s.toLowerCase(Tekst.PL).replaceAll("['’].*", "");
                if (w == null && !s.equals(s.toUpperCase(Tekst.PL)) && rdzen.length() > 2 && rdzen.matches("[a-zéöüäáíóñç]+") && (s.length() > rdzen.length() || !poczatek && (slownik == null || !slownik.zwykle(rdzen))))
                    synchronized (this) {
                        if (nieznane.size() < 30) nieznane.add(rdzen);
                    }
                if (w != null) w = w.substring(0, 1).toUpperCase(Tekst.PL) + w.substring(1);
            }
            m.appendReplacement(o, Matcher.quoteReplacement(w == null ? s : w));
        }
        return m.appendTail(o).toString();
    }

    /** Bez znaków, które głos czyta na głos, i bez resztek złego odczytu. */
    static String czysc(String t) {
        t = t.replaceAll("[=•·_*~|/\\\\<>^]", " ").replaceAll("\\s+", " ").trim();
        t = t.replaceAll("([.?!…])0 (?=\\p{L})", "$1 O ");
        t = t.replaceAll("(?<=\\p{L})([.…]+|[?!]+)[\\p{Ll}\\d]{1,2}(?=$| -| ?\\p{Lu})", "$1");        // "bardzo.a"
        t = t.replaceAll("(?<=\\p{L})\\.(?=\\p{Ll})", " ").replaceAll("(?<=\\p{L}),(?=\\p{Ll})", " ").replaceAll("(?<=\\p{L}),(?=\\p{Lu})", ", ").replaceAll("(?<=\\p{L}),? ?\\.,(?=\\s|$)", ".");
        Matcher m = Pattern.compile("[.,;:?!…]{2,}").matcher(t);     // kilka znaków naraz: zostaje jeden, najważniejszy
        StringBuffer o = new StringBuffer();
        while (m.find()) {
            String s = m.group();
            m.appendReplacement(o, s.contains("?") ? s.contains("!") ? "?!" : "?" : s.contains("!") ? "!" : s.contains("..") || s.contains("…") ? "…" : s.contains(".") ? "." : ",");
        }
        t = m.appendTail(o).toString();
        t = t.replaceAll("(?<=[.?!…,:]) ?[-–—]+ ?(?=\\p{L})", " ").replaceAll("(?<=\\p{L}) [-–—]+ ?(?=\\p{Lu})", ". ").replaceAll("^[ \\-–—.,]+|(?<=[.?!…])[ \\-–—]+$|[ \\-–—,]+$", "");
        t = t.replaceAll("(?<=\\p{L})[-–—](?=\\p{L})", " ").replaceAll(" [-–—]+ ", ", ");
        return t.replaceAll("\\s+", " ").trim();
    }
}
