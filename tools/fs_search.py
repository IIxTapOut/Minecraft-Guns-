"""Search Freesound for CC0 sounds (HTML search page, no API key). Prints id|title|dur|sr|downloads|user."""
import re, sys, html, urllib.parse, urllib.request
def search(q, pages=1):
    out = []
    for p in range(1, pages + 1):
        url = ('https://freesound.org/search/?q=' + urllib.parse.quote_plus(q) +
               '&f=license%3A%22Creative+Commons+0%22&page=' + str(p))
        s = urllib.request.urlopen(url, timeout=30).read().decode('utf8', 'replace')
        for m in re.finditer(r'<div\s+class="bw-player"(.*?)tabindex', s, re.S):
            b = m.group(1)
            g = lambda k: (re.search(r'data-' + k + r'="([^"]*)"', b) or [None, ''])[1]
            out.append(dict(id=g('sound-id'), user=g('username'), title=html.unescape(g('title')),
                            dur=float(g('duration') or 0), sr=g('samplerate'), dl=g('num-downloads'),
                            ogg=g('ogg').replace('-lq.', '-hq.'), spec=g('spectrum')))
    return out
if __name__ == '__main__':
    seen = set()
    for q in sys.argv[1:]:
        print('##', q)
        for r in search(q):
            if r['id'] in seen: continue
            seen.add(r['id'])
            print(f"{r['id']}|{r['title'][:60]}|{r['dur']:.2f}s|{r['sr']}|{r['dl']}|{r['user']}")
