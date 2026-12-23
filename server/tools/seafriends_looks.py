"""Makes LOOKS in benflix_seafriends.py from the old sea friend pictures (PNG files).

    python3 server/tools/seafriends_looks.py <folder>

The folder holds <set>_<animal>_<colour>.png for sets 0 (Nov 18 2026) and 1 (Dec 3 2026), animals 0-7 and the browser's
colours 0-7, drawn with that day's server/web/js/sea.js (256 x 256). Set 2 is the lifelike 3D one of Dec 23 2026:
2_<animal>_<colour>.png is commit 7f64162's server/web/img/sea/<animal>_<colour>.jpg as a 400 x 400 PNG, in the app's
colours. LOOKS keeps what it has for a set whose files aren't in the folder. Prints how far apart the two closest drawings are.
"""

import base64
import os
import re
import sys
import zlib

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import benflix_seafriends as sea  # noqa: E402

WEB = (0, 1, 2, 4, 6, 3, 5, 7)  # the app's colour order, as the browser numbered them
old = [bytes(x[2]) for x in sea.known()]
looks = []
for s in range(3):
    for a in range(8):
        for c in range(8):
            path = f"{sys.argv[1]}/{s}_{a}_{WEB[c] if s < 2 else c}.png"
            if not os.path.exists(path):
                looks.append(old[len(looks)])
                continue
            with open(path, "rb") as f:
                looks.append(bytes(sea.look(f.read())))
text = base64.b64encode(zlib.compress(b"".join(looks), 9)).decode()
path = sea.__file__
with open(path) as f:
    code = f.read()
lines = "\n".join(f'    "{text[i : i + 150]}"' for i in range(0, len(text), 150))
with open(path, "w") as f:
    f.write(re.sub(r"LOOKS = \(\n.*?\n\)", lambda _: f"LOOKS = (\n{lines}\n)", code, flags=re.S))
print(len(text), "letters; closest two pictures:", min((sum(abs(x - y) for x, y in zip(p, q)) / len(p), i, j) for i, p in enumerate(looks) for j, q in enumerate(looks[:i])))
