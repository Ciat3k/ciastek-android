"""Laczenie Ciastka na komputerze z Ciastkiem w telefonie przez domowe Wi-Fi.

Obie strony znaja kod parowania, a z niego robi sie klucz. Kazda wiadomosc jest zaszyfrowana i podpisana, wiec bez kodu
nikt w sieci jej nie przeczyta ani nie wysle polecenia. Ramka: 4 bajty dlugosci + 16 losowych bajtow + szyfr + 32 bajty podpisu."""
import hashlib
import hmac
import json
import os
import secrets
import socket
import socketserver
import struct
import threading
import time
from collections import OrderedDict, deque

PORT, PORT_SZUKANIA = 47811, 47812
ZNAKI = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"         # bez podobnych do siebie
NAJWIECEJ = 2_000_000


def nowy_kod():
    k = "".join(secrets.choice(ZNAKI) for _ in range(12))
    return "-".join((k[:4], k[4:8], k[8:]))


def klucze(kod):
    czysty = "".join(z for z in kod.upper() if z in ZNAKI)
    glowny = hashlib.pbkdf2_hmac("sha256", czysty.encode(), b"ciastek-parowanie-1", 200_000, 32)
    return {n: hmac.new(glowny, n.encode(), hashlib.sha256).digest() for n in ("szyfr-do-pc", "podpis-do-pc", "szyfr-do-tel", "podpis-do-tel", "szukanie")}


def _strumien(klucz, losowe, ile):
    wynik = bytearray()
    for i in range((ile + 31) // 32):
        wynik += hmac.new(klucz, losowe + struct.pack(">I", i), hashlib.sha256).digest()
    return bytes(wynik[:ile])


def zamknij(k, dokad, dane, wiazanie=b""):
    """wiazanie: losowe bajty pytania, zeby odpowiedzi nie dalo sie podmienic na starsza."""
    tekst, losowe = json.dumps(dane, ensure_ascii=False).encode(), os.urandom(16)
    szyfr = bytes(a ^ b for a, b in zip(tekst, _strumien(k["szyfr-" + dokad], losowe, len(tekst))))
    return losowe + szyfr + hmac.new(k["podpis-" + dokad], wiazanie + losowe + szyfr, hashlib.sha256).digest()


def otworz(k, dokad, ramka, wiazanie=b""):
    """Zwraca dane albo None, gdy podpis sie nie zgadza."""
    if len(ramka) < 50:
        return None
    losowe, szyfr, podpis = ramka[:16], ramka[16:-32], ramka[-32:]
    if not hmac.compare_digest(podpis, hmac.new(k["podpis-" + dokad], wiazanie + losowe + szyfr, hashlib.sha256).digest()):
        return None
    try:
        return json.loads(bytes(a ^ b for a, b in zip(szyfr, _strumien(k["szyfr-" + dokad], losowe, len(szyfr)))))
    except ValueError:
        return None


def czytaj_ramke(gniazdo):
    def dokladnie(ile):
        b = b""
        while len(b) < ile:
            kawalek = gniazdo.recv(min(65536, ile - len(b)))
            if not kawalek:
                raise OSError("koniec połączenia")
            b += kawalek
        return b
    ile = struct.unpack(">I", dokladnie(4))[0]
    if not 50 <= ile <= NAJWIECEJ:
        raise OSError("zły rozmiar")
    return dokladnie(ile)


def adres_mac():
    import uuid
    m = uuid.getnode()
    return "" if m >> 40 & 1 else ":".join(f"{m >> s & 255:02x}" for s in range(40, -1, -8))       # 1 = zmyslony


class Most:
    """Serwer na komputerze. obsluz(dane) dostaje rozszyfrowana wiadomosc i zwraca odpowiedz."""

    def __init__(self, kod, obsluz):
        self.k, self.obsluz = klucze(kod), obsluz
        self.widziane, self.bledy, self.blokada = OrderedDict(), {}, threading.Lock()
        self.zdarzenia, self.ostatnio = deque(maxlen=50), 0
        most = self

        class Rozmowca(socketserver.BaseRequestHandler):
            def handle(self):
                self.request.settimeout(40)
                skad = self.client_address[0]
                ile, od = most.bledy.get(skad, (0, 0))
                if ile > 20 and time.time() - od < 300:         # ktos zgaduje
                    return
                try:
                    ramka = czytaj_ramke(self.request)
                    dane = otworz(most.k, "do-pc", ramka)
                    if not dane or not most._swieza(dane, ramka[:16]):
                        most.bledy[skad] = (ile + 1, time.time())
                        return
                    most.bledy.pop(skad, None)
                    most.ostatnio = time.time()
                    odp = zamknij(most.k, "do-tel", most.obsluz(dane), ramka[:16])
                    self.request.sendall(struct.pack(">I", len(odp)) + odp)
                except (OSError, struct.error):
                    pass
        socketserver.ThreadingTCPServer.allow_reuse_address = False
        socketserver.ThreadingTCPServer.daemon_threads = True
        self.serwer = socketserver.ThreadingTCPServer(("0.0.0.0", PORT), Rozmowca)
        self.udp = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        self.udp.bind(("0.0.0.0", PORT_SZUKANIA))
        threading.Thread(target=self.serwer.serve_forever, daemon=True).start()
        threading.Thread(target=self._odpowiadaj, daemon=True).start()

    def _swieza(self, dane, losowe):
        """Ta sama wiadomosc drugi raz albo sprzed kilku minut jest odrzucana."""
        if abs(time.time() - dane.get("czas", 0) / 1000) > 300:
            return False
        with self.blokada:
            if losowe in self.widziane:
                return False
            self.widziane[losowe] = 1
            while len(self.widziane) > 5000:
                self.widziane.popitem(last=False)
        return True

    def _odpowiadaj(self):
        """Telefon pyta cala siec "gdzie jestes", a odpowiada tylko komputer z tym samym kodem."""
        while True:
            try:
                b, skad = self.udp.recvfrom(200)
                if len(b) == 48 and hmac.compare_digest(b[16:], hmac.new(self.k["szukanie"], b"kto" + b[:16], hashlib.sha256).digest()):
                    self.udp.sendto(hmac.new(self.k["szukanie"], b"ja" + b[:16], hashlib.sha256).digest(), skad)
            except ConnectionResetError:        # Windows zglasza tak nieodebrana odpowiedz
                continue
            except OSError:
                return

    def polaczony(self):
        return time.time() - self.ostatnio < 90

    def zdarzenie(self, typ, tekst=""):
        self.zdarzenia.append({"typ": typ, "tekst": tekst[:500], "czas": int(time.time())})

    def oddaj_zdarzenia(self):
        z = []
        while self.zdarzenia:
            z.append(self.zdarzenia.popleft())
        return [x for x in z if time.time() - x["czas"] < 3600]

    def zamknij(self):
        self.serwer.shutdown()
        self.serwer.server_close()
        self.udp.close()
