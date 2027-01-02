"""Lokalny glos lektora (Piper, numer 4 z tabletu): dziala bez internetu, wymawia obce imiona i dodaje uczucia. Te same wzory co w aplikacji na Androida."""
import re
import unicodedata
import tarfile
import threading
import wave

from czytnik import MODELE, pobierz_plik

NAZWA = "pl_PL-meski_wg_glos-medium"
ADRES = f"https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-{NAZWA}.tar.bz2"
SUMA = "52e092f458470d109ccc1420fb615ed8354a67c0a4b38c9d800a4b97296673d7"
_glos, _zamek, _wczytywanie = None, threading.Lock(), threading.Lock()


def gotowy():
    return _glos is not None


def wczytaj():
    """Pobiera model (67 MB, tylko raz) i go rozgrzewa, zeby pierwsze zdanie nie czekalo."""
    global _glos
    with _wczytywanie:
        if _glos:
            return
        model = MODELE / f"{NAZWA}.onnx"
        if not model.exists() or not model.with_suffix(".onnx.json").exists():
            paczka = MODELE / "glos.tar.bz2"
            pobierz_plik(ADRES, paczka, SUMA)
            with tarfile.open(paczka) as t:
                for p in sorted(t.getmembers(), key=lambda p: not p.name.endswith(".json")):      # model na koncu, bo po nim widac, ze jest komplet
                    if p.isfile() and p.name.endswith((".onnx", ".onnx.json")):
                        (MODELE / p.name.split("/")[-1]).write_bytes(t.extractfile(p).read())
            paczka.unlink()
        from piper import PiperVoice
        g = PiperVoice.load(str(model))
        list(g.synthesize("Tak."))
        _glos = g


# ----- imiona -----

IMIONA = dict(x.split("=") for x in (
    "aaron=eron;abby=abi;abigail=abigejl;adrian=adrian;aidan=ejden;aiden=ejden;alice=alis;amy=ejmi;andrew=endriu;andy=endi;angela=andżela;angelica=andżelika;angelina=andżelina;andrews=endrius;"
    "angie=endżi;annie=ani;anthony=antoni;archie=arczi;ashley=eszli;austin=ostin;barry=bary;becky=beki;beth=bet;betty=beti;billy=bili;blake=blejk;bobby=bobi;brandon=brendon;brian=brajan;"
    "bruce=brus;bryan=brajan;caitlin=kejtlin;caleb=kejleb;cameron=kameron;carl=karl;carol=karol;caroline=karolajn;casey=kejsi;cathy=kefi;charles=czarls;charlie=czarli;charlotte=szarlot;"
    "chase=czejs;chelsea=czelsi;chloe=kloi;chris=kris;christian=kristian;christine=kristin;christopher=kristofer;chuck=czak;claire=kler;clark=klark;claude=klod;cody=kodi;cole=kol;colin=kolin;"
    "connor=konor;courtney=kortni;craig=krejg;crystal=kristal;cynthia=syntia;daisy=dejzi;dale=dejl;danny=deni;darren=daren;dave=dejw;david=dejwid;dean=din;debbie=debi;debra=debra;delilah=dilajla;"
    "denise=denis;derek=derek;diane=dajan;donna=dona;doug=dag;douglas=daglas;drew=dru;duncan=dankan;dustin=dastin;dwayne=dłejn;dwight=dłajt;dylan=dylan;earl=erl;eddie=edi;edward=edłord;"
    "eileen=ajlin;elaine=elejn;ellie=eli;emily=emili;emma=ema;eric=erik;erica=erika;erin=erin;ethan=itan;eugene=judżin;eve=iw;faith=fejt;frances=frensis;francis=frensis;frank=frenk;freddie=fredi;"
    "freddy=fredi;gabe=gejb;gary=gary;gavin=gewin;gene=dżin;geoff=dżef;george=dżordż;gerald=dżerald;gina=dżina;ginny=dżini;glenn=glen;grace=grejs;greg=greg;gwen=głen;hailey=hejli;hannah=hana;"
    "harry=hary;harvey=harwi;hayley=hejli;heather=heder;heidi=hajdi;henry=henri;howard=hałard;hugh=hju;ian=ijan;isaac=ajzak;ivy=ajwi;jack=dżek;jackie=dżeki;jackson=dżekson;jacob=dżejkob;"
    "jake=dżejk;james=dżejms;jamie=dżejmi;jane=dżejn;janet=dżanet;jason=dżejson;jay=dżej;jean=dżin;jeff=dżef;jeffrey=dżefri;jen=dżen;jennifer=dżenifer;jenny=dżeni;jeremy=dżeremi;jerry=dżery;"
    "jess=dżes;jesse=dżesi;jessica=dżesika;jessie=dżesi;jill=dżil;jim=dżim;jimmy=dżimi;joan=dżołn;joe=dżoł;joel=dżoel;joey=dżoi;john=dżon;johnny=dżoni;jon=dżon;jonathan=dżonatan;jordan=dżordan;"
    "joseph=dżozef;josh=dżosz;joshua=dżoszua;joyce=dżojs;judy=dżudi;julia=dżulia;julian=dżulian;julie=dżuli;juliet=dżuliet;justin=dżastin;karen=karen;kate=kejt;katherine=katrin;kathleen=katlin;"
    "kathy=kati;katie=kejti;keith=kif;kelly=keli;ken=ken;kenneth=kenet;kenny=keni;kevin=kewin;kyle=kajl;kyra=kajra;larry=lary;laura=lora;lauren=loren;laurie=lori;lee=li;leon=lion;leslie=lesli;"
    "lewis=luis;lily=lili;lisa=lisa;logan=logan;louis=luis;louise=luiz;lucas=lukas;lucy=lusi;luke=luk;lynn=lin;maggie=megi;marc=mark;maria=maria;marie=mari;marjorie=mardżori;marshall=marszal;"
    "martha=marta;marvin=marwin;mary=mery;mason=mejson;matt=met;matthew=metju;maureen=morin;max=maks;megan=megan;melissa=melisa;meredith=meredit;michael=majkel;michelle=miszel;mickey=miki;"
    "miguel=migel;mike=majk;miles=majls;millie=mili;molly=moli;monica=monika;morgan=morgan;nancy=nensi;naomi=nejomi;natalie=natali;nate=nejt;nathan=nejtan;neal=nil;neil=nil;nicholas=nikolas;"
    "nick=nik;nicole=nikol;nigel=najdżel;noah=noa;oliver=oliwer;olivia=oliwia;owen=ołen;paige=pejdż;patrick=patrik;patty=peti;paul=pol;paula=pola;penny=peni;perry=pery;pete=pit;peter=piter;"
    "phil=fil;philip=filip;phoebe=fibi;quinn=kłin;rachel=rejczel;ralph=ralf;randy=rendi;raymond=rejmond;ray=rej;rebecca=rebeka;reggie=redżi;reese=ris;rhett=ret;richard=riczard;rick=rik;ricky=riki;"
    "riley=rajli;robin=robin;roger=rodżer;ronnie=roni;rose=rołz;rosie=rouzi;ross=ros;roy=roj;russell=rasel;ruth=rut;ryan=rajan;sally=sali;samantha=samanta;sammy=semi;sarah=sara;scott=skot;"
    "sean=szon;seth=set;shane=szejn;shannon=szenon;sharon=szeron;shaun=szon;shawn=szon;sheila=szila;shelby=szelbi;shelly=szeli;shirley=szirli;simon=sajmon;skyler=skajler;sophia=sofia;sophie=sofi;"
    "stacy=stejsi;stanley=stenli;stella=stela;stephanie=stefani;stephen=stiwen;steve=stiw;steven=stiwen;stewart=stjuart;stuart=stjuart;sue=su;susan=suzan;suzy=suzi;tammy=tami;taylor=tejlor;"
    "terry=tery;theo=tio;theresa=teresa;thomas=tomas;tiffany=tifani;tim=tim;timothy=timoti;tina=tina;toby=tobi;todd=tod;tommy=tomi;tony=toni;tracy=trejsi;travis=trewis;trevor=trewor;tucker=taker;"
    "tyler=tajler;vanessa=wanesa;vernon=wernon;veronica=weronika;vicky=wiki;victor=wiktor;victoria=wiktoria;vince=wins;vincent=wincent;violet=wajolet;virginia=wirdżinia;walter=łolter;wanda=wanda;"
    "warren=łoren;wayne=łejn;wendy=łendi;wesley=łesli;will=łil;william=łiliam;willie=łili;zach=zak;zachary=zakari;zoe=zołi;cooper=kuper;geller=geler;johnson=dżonson;jones=dżołns;miller=miler;"
    "moore=mur;smith=smif;white=łajt;wilson=łilson;washington=łoszington;youtube=jutub;brockton=brokton;boston=boston;texas=teksas;conan=konan;tug=tag;patricia=patrisza;marines=marins;"
    "orlando=orlando;bob=bob;cole's=kols;taurus=taurus;chicago=szikago;jersey=dżerzi;york=jork;hollywood=holiłud;las vegas=las wegas"
).split(";"))
POLSKIE = {"willa", "willi", "willą", "willę", "pola", "marka", "rana", "rany", "sama", "jona", "roya"}


def _odmien(w, k):
    if w.endswith("i") and re.fullmatch("i?ego|iemu|im", k):
        return w + k.removeprefix("i")
    return w + ("em" if k == "m" and w[-1] not in "aeiouyąęó" else k)


def imie(s, czeste=lambda s: False):
    """Jak sie mowi to imie albo None. Zna tez odmienione: 'Waynem', 'Kyrę', "Mike'a"."""
    s = s.lower().replace("’", "'")
    if s in POLSKIE or len(s) < 3:
        return None
    if s in IMIONA:
        return IMIONA[s]
    if "'" in s:
        a, k = s.split("'", 1)
        return _odmien(IMIONA[a], k) if a in IMIONA else None
    for i in (1, 2, 3):
        a, k = s[:-i], s[-i:]
        if len(a) < 3:
            break
        if a in IMIONA and re.fullmatch("a|owi|em|iem|u|ie|y|i|ą|ę|o|ów|ami|om|go|mu|m", k):
            return _odmien(IMIONA[a], k)
        if a + "e" in IMIONA and re.fullmatch("a|owi|em|iem|ie|i|ą|ę|m", k) and not czeste(s):      # "Jakie" to nie odmieniony Jake
            return _odmien(IMIONA[a + "e"], k)
    if len(s) > 4 and s[-1] in "xslz" and s[:-1] in IMIONA:
        return IMIONA[s[:-1]]               # "Waynex": litera z tla
    w = IMIONA.get(s + "a")
    if w and w.endswith("a"):
        return w[:-1] + "y"
    w = IMIONA.get(s[:-1] + "a")
    return w[:-1] + s[-1] if w and w.endswith("a") and s[-1] in "ęąyio" else None


def wymowa(t, czeste=lambda s: False):
    """Obce imiona zapisane tak, jak sie je mowi."""
    def zamien(m):
        w = imie(m[0], czeste) if m[0][0].isupper() else None
        return w[0].upper() + w[1:] if w else m[0]
    return re.sub(r"[^\W\d_]+(?:['’][a-ząćęłńóśźż]{1,4})?", zamien, t)


# ----- uczucia -----

PYTAJNIK = re.compile(r"(?i)(?:(?:a|i|no|to|więc|ale|hej) )?(?:kto|kogo|komu|kim|co|czego|czemu|czym|gdzie|skąd|dokąd|kiedy|jak|jaki[^\W\d_]*|jaka|który|która|które|dlaczego|po co|ile|ilu|na co|o co|w czym|od kiedy|do kogo|z kim)\b.*")
ZDZIWIENIE = re.compile(r"(?i)(?:że |no |ale )?(?:co|serio|naprawdę|poważnie|czyżby|jak to|żartujesz|zwariował[^\W\d_]*|oszalał[^\W\d_]*|że jak|doprawdy|na serio)|(?:co ty|co wy|co ja) .*|co (?:jest|do) (?:kurwy|diabła|cholery|licha|chuja)|co to ma być")
SMUTEK = re.compile(r"(?i).*(?:^|[\W\d_])(?:przepraszam|żegnaj[^\W\d_]*|niestety|umarł[^\W\d_]*|zmarł[^\W\d_]*|nie żyje|nie żyją|umiera[^\W\d_]*|tęsknię|tęskni[^\W\d_]*|wybacz|przykro|pogrzeb[^\W\d_]*|smutn[^\W\d_]*|płaka[^\W\d_]*|płacz[^\W\d_]*|samotn[^\W\d_]*|straciłe?a?m|nie ma go już|nie ma jej już|nie mogę bez ciebie|boję się)(?:$|[\W\d_]).*")
GROZBA = re.compile(r"(?i).*(?:^|[\W\d_])(?:pożałuje[^\W\d_]*|zabiję|zajebię|zatłukę|ukatrupię|rozwalę|zniszczę cię|ostrzegam|ostatni raz mówię|zapłacisz za|zapłacicie za|nie radzę|zginiesz|zginiecie|zakopię|wykończę|dorwę|połamię|odetnę ci|obetnę ci|utnę ci|urwę ci|powybijam|nie ręczę|policzymy się|nie żyjesz|już po tobie)(?:$|[\W\d_]).*")
TEMPO = {"urwane": -.17, "smutek": -.19, "groza": -.15}


def podziel(t):
    """Kawalki (tekst, uczucie, sila). Zwykle sasiednie zdania zostaja razem, bo tak brzmia naturalniej."""
    w = []
    for m in re.finditer(r"(.+?)([.?!…]+)(?=\s|$)|(.+)$", t):
        sam, z, u, sila = (m[1] or m[3]).strip(), m[2] or "", "", 1
        if not sam:
            continue
        if "?" in z:
            u, sila = ("zdziwienie", .5) if "!" in z or ZDZIWIENIE.fullmatch(sam) else ("pytajnik", .5) if PYTAJNIK.fullmatch(sam) else ("pytanie", 1)
            z = "?"
        elif "!" in z:
            z = "!"
        elif "…" in z or ".." in z:
            u, z = "urwane", "..."
        elif GROZBA.fullmatch(sam):
            u = "groza"
        elif SMUTEK.fullmatch(sam):
            u = "smutek"
        if w and not u and not w[-1][1]:
            w[-1] = (w[-1][0] + " " + sam + z, "", 0)
        else:
            w.append((sam + z, u, sila if u else 0))
    return w


def _okresy(x, hz):
    """Co 5 ms dlugosc jednego drgania strun glosowych albo 0, gdy gloska jest bezdzwieczna."""
    import numpy as np
    krok, okno = hz // 200, 1024
    y = np.pad(x, (okno // 2, okno))
    ramki = np.lib.stride_tricks.sliding_window_view(y, okno)[:len(x):krok] * np.hanning(okno)
    kor = np.fft.irfft(np.abs(np.fft.rfft(ramki, 2 * okno, axis=1)) ** 2, axis=1)[:, :okno]
    lo, hi = hz // 260, hz // 65
    k = lo + kor[:, lo:hi].argmax(1)
    glosno = np.sqrt((ramki ** 2).mean(1)) >= .012
    w = np.where(glosno & (kor[np.arange(len(k)), k] > .4 * kor[:, 0]), k, 0)
    o = w.copy()
    for i in range(2, len(w) - 2):          # pojedyncze skoki o oktawe
        s = np.sort(w[i - 2:i + 3][w[i - 2:i + 3] > 0])
        if w[i] and len(s) > 2 and not .75 < w[i] / s[len(s) // 2] < 1.33:
            o[i] = s[len(s) // 2]
    return o, krok


def zmien_ton(x, hz, krzywa):
    """Zmienia wysokosc, a nie dlugosc ani barwe (PSOLA). krzywa(ulamek 0-1) to mnoznik."""
    import numpy as np
    w, krok = _okresy(x, hz)
    znaki, i = [], 0
    while i < len(x):
        o = int(w[min(len(w) - 1, i // krok)])
        if not o:
            znaki.append((i, 0))
            i += krok
            continue
        ramka = o // 4 if znaki and znaki[-1][1] else o // 2
        lewo = max(0, i - ramka, znaki[-1][0] + o // 2 if znaki else 0)
        kaw = x[lewo:min(len(x), i + max(2, ramka))]
        m = lewo + int(kaw.argmax()) if len(kaw) else i
        znaki.append((m, o))
        i = m + o
    wy, suma, j, t = np.zeros(len(x) + hz // 5), np.zeros(len(x) + hz // 5), 0, float(znaki[0][0])
    while t < len(x):
        while j + 1 < len(znaki) and abs(znaki[j + 1][0] - t) <= abs(znaki[j][0] - t):
            j += 1
        m, o = znaki[j]
        d = o or krok
        g0, g1 = max(0, m - d), min(len(x), m + d)
        p = int(t) - (m - g0)
        if p >= 0:
            ok = np.hanning(2 * d + 1)[g0 - m + d:g1 - m + d]
            wy[p:p + g1 - g0] += x[g0:g1] * ok
            suma[p:p + g1 - g0] += ok
        t += d / krzywa(t / len(x)) if o else d
    return (wy / np.maximum(suma, .35))[:len(x)]


def _koncowka(ile_s, dlugosc, do, od=1.0):
    pocz = max(0, 1 - ile_s / dlugosc)
    return lambda u: od if u < pocz else od + (do - od) * ((u - pocz) / max(1e-6, 1 - pocz)) ** 1.3


def dodaj_uczucie(x, hz, u, s, ostatni):
    import numpy as np
    x = x / max(.01, np.abs(x).max())
    gdzie = np.flatnonzero(np.abs(x) > .02)
    if not len(gdzie):
        return x
    x = x[max(0, gdzie[0] - hz // 50):gdzie[-1] + hz // 12]
    dl, glosno, cisza = len(x) / hz, .88, 0 if ostatni else .1
    if u == "urwane":
        x = zmien_ton(x, hz, _koncowka(.6, dl, 1 + .16 * s))
        ile = min(len(x), int(hz * .45))
        x[-ile:] *= np.linspace(1, 1 - .6 * s, ile)
        glosno, cisza = glosno - .07 * s, 0 if ostatni else .35 * s
    elif u == "pytanie":
        x = zmien_ton(x, hz, _koncowka(.45, dl, 1 + .45 * s))
    elif u == "pytajnik":
        x = zmien_ton(x, hz, lambda q: 1 + s * (.22 * np.exp(-((q * dl - .15) / .2) ** 2) + .14 * max(0, q - .75) / .25))
    elif u == "zdziwienie":
        x = zmien_ton(x, hz, _koncowka(.5, dl, 1 + .7 * s, 1 + .1 * s))
        glosno += .1 * s
    elif u == "smutek":
        x = zmien_ton(x, hz, lambda q: 1 - s * (.05 + .08 * q))
        glosno -= .16 * s
    elif u == "groza":
        x = zmien_ton(x, hz, lambda q: 1 - .14 * s)
    return np.concatenate([x / max(.01, np.abs(x).max()) * glosno, np.zeros(int(hz * cisza))])


def bezpieczny(t):
    """Same polskie litery, cyfry i zwykle znaki. Silnik glosu potrafi sie wywrocic razem z programem na obcej literze, np. na "ậ"."""
    from lektor import Slownik
    wynik = []
    for z in t.translate(Slownik.OBCE).replace("’", "'").replace("–", "-").replace("—", "-"):
        if z not in "ąćęłńóśźżĄĆĘŁŃÓŚŹŻ…":
            z = unicodedata.normalize("NFD", z)[0]
            z = z if z.isascii() and (z.isalnum() or z in " .,;:?!'%-") else " "
        wynik.append(z)
    return " ".join("".join(wynik).split())


def nagraj(tekst, plik, tempo=1.18):
    """Zapisuje kwestie do wav. Zwraca (plik, 0, dlugosc w sekundach)."""
    import numpy as np
    from piper import SynthesisConfig
    kawalki, hz, l = [], 22050, podziel(bezpieczny(tekst))
    for i, (t, u, s) in enumerate(l):
        wolniej = TEMPO.get(u, 0) * s if tempo < 1.3 else 0      # gdy goni film, nie zwalnia
        with _zamek:
            czesci = list(_glos.synthesize(t if re.search(r"[.?!…]$", t) else t + ".", SynthesisConfig(length_scale=1 / (tempo * (1 + wolniej)))))
        if czesci:
            hz = czesci[0].sample_rate
            kawalki.append(dodaj_uczucie(np.concatenate([c.audio_float_array for c in czesci]).astype(float), hz, u, s, i == len(l) - 1))
    if not kawalki:
        raise RuntimeError("głos numer 4 nic nie powiedział")
    x = (np.clip(np.concatenate(kawalki), -1, 1) * 32767).astype("<i2")
    with wave.open(plik, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(hz)
        w.writeframes(x.tobytes())
    return plik, 0, len(x) / hz
