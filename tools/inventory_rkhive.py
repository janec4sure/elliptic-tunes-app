"""Refresh the RKhive candidate link inventory. Does not download audio."""
import concurrent.futures
import html
import json
import pathlib
import re
import urllib.parse
import urllib.request

CATEGORIES = "banks bass brass guitar loops noise orchhit organ perc piano strings synth voice wind".split()


def fetch(category):
    page = "https://rkhive.com/" + category + ".html"
    with urllib.request.urlopen(page,timeout=30) as response:
        text = response.read().decode(errors="replace")
    return [{"category":category,"name":html.unescape(name),
             "url":urllib.parse.urljoin(page,html.unescape(url))}
            for url,name in re.findall(r'<a href="([^"]+\.(?:zip|sf2|sfz))"[^>]*>([^<]+)</a>',text,re.I)]


if __name__ == "__main__":
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as executor:
        rows = [row for group in executor.map(fetch,CATEGORIES) for row in group]
    pathlib.Path("docs/rkhive-candidates.json").write_text(json.dumps(rows,indent=2)+"\n")
    print(f"Indexed {len(rows)} candidate links")
