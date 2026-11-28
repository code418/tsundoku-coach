#!/usr/bin/env python3
"""Builds the public privacy page (hosting/index.html) from docs/privacy-policy-draft.md.

The Markdown file stays the single source. The "Notes for the owner" section at its end is left
out of the page. Run from the repo root, then deploy with:
    npx firebase-tools@latest deploy --only hosting
"""
import html
import pathlib
import re

root = pathlib.Path(__file__).resolve().parent.parent
source = (root / "docs" / "privacy-policy-draft.md").read_text(encoding="utf-8")
source = source.split("\n---\n")[0]  # drop the owner's notes


def inline(text: str) -> str:
    text = html.escape(text, quote=False)
    text = re.sub(r"\*\*(.+?)\*\*", r"<strong>\1</strong>", text)
    text = re.sub(r"`(.+?)`", r"<code>\1</code>", text)
    return re.sub(r"(?<![\"=>])(https://[^\s<)]+)", r'<a href="\1">\1</a>', text)


def slug(text: str) -> str:
    return re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")


out, lines, i = [], source.splitlines(), 0
while i < len(lines):
    line = lines[i]
    if line.startswith("# "):
        out.append(f"<h1>{inline(line[2:])}</h1>")
    elif line.startswith("## "):
        out.append(f'<h2 id="{slug(line[3:])}">{inline(line[3:])}</h2>')
    elif line.startswith("> "):
        out.append(f'<p class="notice">{inline(line[2:])}</p>')
    elif line.startswith("- "):
        out.append("<ul>")
        while i < len(lines) and lines[i].startswith("- "):
            out.append(f"<li>{inline(lines[i][2:])}</li>")
            i += 1
        out.append("</ul>")
        continue
    elif line.startswith("|"):
        rows = []
        while i < len(lines) and lines[i].startswith("|"):
            rows.append([c.strip() for c in lines[i].strip("|").split("|")])
            i += 1
        out.append('<div class="table"><table><thead><tr>' + "".join(f'<th scope="col">{inline(c)}</th>' for c in rows[0]) + "</tr></thead><tbody>")
        for row in rows[2:]:
            out.append("<tr>" + "".join(f"<td>{inline(c)}</td>" for c in row) + "</tr>")
        out.append("</tbody></table></div>")
        continue
    elif line.strip():
        out.append(f"<p>{inline(line)}</p>")
    i += 1

page = f"""<!doctype html>
<html lang="en-GB">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Tsundoku Coach privacy policy (draft)</title>
<meta name="robots" content="noindex">
<style>
:root {{ color-scheme: light dark; --page: #F4EFE6; --ink: #2A2622; --soft: #6B6258; --line: #E2D9CA; --green: #1F5C4A; --card: #FFFCF6; }}
@media (prefers-color-scheme: dark) {{ :root {{ --page: #1B1815; --ink: #EFE8DC; --soft: #B5AA9B; --line: #3A342D; --green: #8CCBB3; --card: #25211D; }} }}
body {{ margin: 0; background: var(--page); color: var(--ink); font: 1.0625rem/1.6 system-ui, sans-serif; }}
main {{ max-width: 44rem; margin: 0 auto; padding: 2.5rem 1.25rem 4rem; }}
h1, h2 {{ font-family: Georgia, "Times New Roman", serif; font-weight: 500; line-height: 1.2; text-wrap: balance; }}
h1 {{ font-size: 2.25rem; margin: 0 0 1rem; }}
h2 {{ font-size: 1.5rem; margin: 2.5rem 0 0.5rem; }}
a {{ color: var(--green); overflow-wrap: anywhere; }}
a:focus-visible {{ outline: 2px solid var(--green); outline-offset: 2px; }}
.notice {{ background: var(--card); border: 1px solid var(--line); border-radius: 0.75rem; padding: 1rem 1.25rem; }}
.table {{ overflow-x: auto; }}
table {{ border-collapse: collapse; width: 100%; font-size: 0.95rem; }}
th, td {{ text-align: start; vertical-align: top; padding: 0.6rem 0.75rem; border-bottom: 1px solid var(--line); }}
th {{ color: var(--soft); font-weight: 600; }}
li {{ margin: 0.35rem 0; }}
</style>
</head>
<body>
<main>
{chr(10).join(out)}
</main>
</body>
</html>
"""
(root / "hosting").mkdir(exist_ok=True)
(root / "hosting" / "index.html").write_text(page, encoding="utf-8")
print("wrote hosting/index.html")
