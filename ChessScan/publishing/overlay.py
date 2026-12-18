"""Package the unified Android app and illustrated guide. Only include our practice fixture and system UI."""
import base64
import hashlib
from shutil import copyfile

from release import root, build, out, name, version, captures
out.mkdir(parents=True, exist_ok=True)
apk = name+'.apk'
for name in [apk, f'ChessScan-Source-{version}.zip']:
    copyfile(build/'apk'/name,out/name)
copyfile(root/'LICENSE',out/'LICENSE')
copyfile(root/'README.md',out/'README.md')
copyfile(root/'OVERLAY.md',out/'OVERLAY.md')
copyfile(build/'tests.log',out/'Tests.txt')

steps = [
    ('OHome', 'Open ChessScan: Move Analyzer', 'Open a practice board, switch to ChessScan and tap Start overlay. Float opens your local practice board in a small window.'),
    ('OChoice', 'Choose Find board', 'ChessScan looks up to three times while your practice board returns. Choose Manual if you want to wait for a tap on Start scan.'),
    ('OAllow', 'Allow the floating panel', 'In Android settings choose ChessScan: Move Analyzer. Switch on Allow display over other apps, then go back to the scanner. Notifications are optional.'),
    ('OConsent', 'Approve screen sharing', 'Close private content first. Select Share entire screen and confirm. The panel needs the full display to line up with the squares.'),
    ('OArrow', 'Follow the move', 'Read the move, its source and the estimates for White, a draw and Black. The arrow fades to let the scanner read the board. Tap the move to replay it.'),
    ('OMenu', 'Use the scan controls', 'Tap Menu for Grid, Edit, Scan now, Pause auto, New game and Why & tools. Less closes the menu.'),
    ('OWhy', 'Learn why', 'Tap Why & tools to read the idea. A possible reply appears when the engine line matches the suggested move. Tap Back to return or Adjust to open the scan controls.'),
    ('OAdjust', 'Adjust the board', 'Tap Grid to align the squares or Edit to correct a piece. New game searches the screen for a different board. Less returns to Menu.'),
    ('OReply', 'Play your own move', 'Make any legal move on the practice board. The panel follows either side. Drag the text to move it or tap the minus button to minimize it.'),
    ('GuideExpanded', 'Bring back the panel', 'Choose Show panel in the sharing notification or on the ChessScan home screen. After sharing ends, use Start overlay to begin a new session.'),
    ('blockedAfter', 'When the screen is hidden', 'Retry checks for a visible board. Choose Local board for hints or Set position for Auto Play. Either choice ends sharing. Tap × to stop and close the panel.'),
    ('OSet', 'Check your position', 'Paste FEN or arrange the pieces. Confirm whose turn it is and tap Apply.'),
    ('OLocal', 'Enter moves for hints', 'Move both sides yourself and get a fresh hint each turn. Float shows the local copy. Auto Play runs a demonstration.'),
    ('Review', 'Review completed games', 'Use Game review to open PGN or try Example. Connecting a public Chess.com username is optional and uses the internet.'),
    ('About', 'About and support', 'Benozir Ahmed Hridoy created ChessScan. For help, contact Bakul Ahmed at that.bakul@gmail.com. You can also open privacy information and export the source from About.')
]
cards = []
for i,(image,title,text) in enumerate(steps,1):
    encoded = base64.b64encode((captures/(image+'.png')).read_bytes()).decode()
    cards.append(f'<article><div><b>STEP {i:02}</b><h2>{title}</h2><p>{text}</p></div><img alt="{title}" src="data:image/png;base64,{encoded}"></article>')

page = """<!doctype html><html lang="en"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>ChessScan: Move Analyzer · Quick start</title>
<style>
*{box-sizing:border-box}body{margin:auto;max-width:1150px;padding:30px 4%;background:#0d191e;color:#f4f8f6;font:16px/1.52 system-ui}
main{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,385px),1fr));gap:16px}
article,aside{background:#162930;border-radius:19px;padding:21px}
article{display:flex;gap:14px;align-items:center}img{width:39%;border-radius:10px}
h1,h2,p{margin:6px 0}h1{font-size:clamp(30px,6vw,52px);line-height:1.12}h2{font-size:22px;line-height:1.27}
p{color:#c5d9dc}b{color:#60e5b4;font-size:13px;letter-spacing:1.2px}
a{display:inline-block;color:#08271e;background:#60e5b4;text-decoration:none;font-weight:700;padding:11px 18px;border-radius:12px;margin:14px 0 24px}
aside{margin:16px 0}footer{color:#b2c7ca;font-size:14px}
@media(max-width:470px){article{flex-direction:column;align-items:flex-start}img{width:72%;margin:auto}}
</style><header><b>ANDROID 10+ · VERSION @version@</b><h1>ChessScan: Move Analyzer</h1>
<p>Learn from a visible 2D practice board. Use only where chess assistance is allowed.</p>
<a href="ChessScan-Move-Analyzer-@version@.apk" download>Install ChessScan @version@</a></header><main>""" + ''.join(cards) + """
</main><aside><h2>If the board is hard to read</h2>
<p>Use Align board to fit the grid. Learn start can learn a new piece theme from its starting position. During Auto, use Menu if the scan controls are hidden.</p>
<p>If the screen is protected, choose Local board to enter the pieces or paste FEN. Scanning cannot read protected content. Pause auto suspends scans. The × button ends screen access.</p></aside>
<footer>Created by Benozir Ahmed Hridoy · Contact Bakul Ahmed at that.bakul@gmail.com · bakul.tech</footer></html>"""
(out/'START-HERE.html').write_text(page.replace('@version@',version),encoding='utf-8')
with (out/'SHA256SUMS').open('w') as stream:
    for f in sorted(out.iterdir()):
        if f.is_file() and f.name!='SHA256SUMS':
            with f.open('rb') as contents:
                stream.write(hashlib.file_digest(contents,'sha256').hexdigest()+'  '+f.name+'\n')
print(out)
