# ChessScan: Move Analyzer

Created by **Benozir Ahmed Hridoy**. Contact **Bakul Ahmed** at [that.bakul@gmail.com](mailto:that.bakul@gmail.com).

Explore standard chess positions offline, from the first move to the endgame. Use ChessScan for solo practice and reviews where assistance is allowed. It runs on Android 10 or later on ARM64, ARMv7 with NEON and x86-64.

## One app for practice and scanning

Install **ChessScan-Move-Analyzer-1.7.2.apk**. Open **ChessScan: Move Analyzer**. Choose **Start overlay** to scan a visible practice board in another app, or **Float** for your own ChessScan board in picture-in-picture.

Version 1.7.2 uses the compact 1.7 menu and retains the scanner and tracking improvements from 1.7.1. Move Analyzer and the scanner share the Android package **app.boardlight**. A matching signing key allows an in-place update of Move Analyzer. The earlier **app.boardlight.overlay** package has separate private storage. Its reviews and settings stay in that app. Keep it installed if you need that data and use the original PGN files to import games into 1.7.2.

## Start here

1. On the practice puzzle tap **Show hint**, then the white queen on h5 and f7. **Undo** reopens the puzzle. **Reset** also offers the starting position.
2. Tap **Open image** to pick a clear 2D board with all 64 squares. ChessScan reads just the image you select. **Hold to compare** shows the original board. Check the orange squares, bottom color, side to move and castling rights. Correct pieces with the palette, then tap **Analyze**. **Replace** opens the picker again.
3. For a position code, use **Edit → Paste FEN → Apply**. Turn on **Auto hints after each move** below the board for continuous practice. Try **Auto Play → Use practice position** for a demonstration.
4. Tap **Guide** for instructions, or **About** for contact information, privacy, credits and the source code.

The same app includes bot practice, game review, image import, FEN, estimates, live scanning and Auto Play. Android asks for screen sharing only when you start the live scanner. ChessScan never sends touches to another app.

## Play a bot or review a game

- **Bot practice** opens a new game or uses your practice position. Pick a side and play the Easy, Club or Full bot. Auto hints help on your turns. The bot uses Stockfish at the chosen difficulty, and your hints follow the same two-search plan as practice. **Undo** takes back your turn and the reply. From a live overlay, **Menu → Why & tools → Bot** ends sharing and takes the last confirmed board into practice.
- **Game review → Example** opens a short game. Use **Paste PGN**, **Open file** or Android Share to import finished standard games. Use at most 100 Event sections, 4 MB per file, 524,288 characters and 1,200 half-moves per game. Unsupported variants and unfinished games are skipped. Imports keep the main line. Reopening a matching game uses its existing review.
- Follow the score chart, pick a flagged move and compare **Played** with the suggested alternative. Tap **Why?** for the explanation. Step through the continuation or choose **Practice this position**. **Options** opens a deeper review or deletes the local copy. Reviews resume from saved progress when ChessScan reopens.
- **Game review → Connect** is optional. After confirmation it requests the newest published standard game for a public Chess.com username and periodically checks for new finished games. There is no password. Availability depends on the public archive, Android scheduling and internet access. **Disconnect** stops checks and forgets sync settings. Delete saved reviews separately. A PGN import works offline in either edition.

## Auto Play

Tap **Float** for picture-in-picture. For a demonstration choose **Auto Play → New game**, **Use practice position** or **Set up board or paste FEN**. During live scanning, **Menu → Why & tools → Auto Play** ends sharing and opens a playable copy of the last confirmed position. ChessScan moves both sides on its own board.

- **Take over a move** by tapping a piece. Its legal targets appear and the timer waits. Tap a target to play your move or tap the piece again to release the timer. Automatic replies follow the move you actually played. You can choose any of the four promotions.
- **Adjust the pace** by tapping the time button. The intervals are 1.5, 3, 5 and 8 seconds per move, measured from the last move. The search runs during the interval. A slow result gets at least 0.8 seconds on screen before the move.
- **Pause** stops both sides. You can still play by hand and tap **Play** to resume. **Undo** goes back one move. **Restart** returns to the position that opened the demo. **Edit** sets a new starting point.
- **Float** opens a picture-in-picture board on supported devices. Tap it for pause and play. Expand it to make your own move. If the activity becomes fully hidden, playback pauses. Start your external recorder separately. Auto Play does not record, capture the screen or upload anything.
- The demo stops at checkmate, stalemate and recognized draws. It automatically claims a threefold repetition within the demonstration. A new Auto Play session starts a fresh history. Engine labels, position estimates and credit information stay available in ChessScan.

## If a screen restricts capture

Android can return a blank image or hide overlays. On blank input, ChessScan clears the hint and pauses. **Retry** checks again. **Set position** ends sharing and opens the Auto Play editor. Use **Apply** to begin the demonstration. **Local board** stops screen sharing and opens the last confirmed position for you to check. If the panel is hidden, open ChessScan and use **Auto Play → Local board with hints**.

Enter a position with **Paste FEN** or place pieces, confirm the turn, castling and en passant, then tap **Apply**. Hints and estimates update after each move you enter. Changes on a protected screen are invisible to ChessScan. **Float** shows your copy in picture-in-picture. Tap **Auto Play** to have ChessScan move both sides on that copy.

## Scan a practice board

1. Open a practice board in your preferred app, then launch **ChessScan: Move Analyzer**. Close private content first. Tap **Start overlay → Find board** to look for the board as ChessScan steps aside. If the app is still switching screens, the scanner makes up to two more attempts. Choose **Manual** to wait for your tap. In Android Settings, select **ChessScan: Move Analyzer**, allow display over other apps and go back. Approve sharing the entire screen.
2. After the panel appears, ChessScan steps into the background. Keep all 64 squares visible. If you chose **Manual** or the board was not visible yet, return to your 2D practice board and tap **Start scan**. ChessScan finds the board, estimates the bottom color and reads the pieces. Clear openings and some positions in progress start automatically.

If a preview appears, **Hold to compare** shows the original board. Check **White below** or **Black below** against the file labels, then choose who moves next. Confirm any orange squares, castling rights and en passant. Tap **Start auto**. There is no need to replay earlier moves.

Auto waits for two matching readings of a change, checks it against legal moves and gives a hint for the side to move. It follows one move or a move and a reply, including a board flip. If three or four individual moves passed, even during a board flip, it can also catch up when a clear last-move highlight and the legal move sequences give one consistent position. During a replay, Auto can recognize a return to one of the last 32 confirmed positions from the same game. It checks the highlighted move or a recognized opening before restoring the saved turn, rights and counters. It keeps looking during analysis and checks the board again before showing the hint. The arrow clears after about 1.35 seconds so the next scan has a clear view. The move and source stay in the panel. Tap **Menu → Why & tools** for the explanation. Play your own move on the practice board.

| To do this | Use |
| --- | --- |
| Open the original controls | **Menu** shows Grid, Edit, Scan now, Pause auto, New game and Why & tools. **Less** returns to the compact strip on every screen size. When a menu covers the board, move it or close it to resume scans. Cancelling Grid or Edit restores tracking. |
| Understand a hint | **Menu → Why & tools** explains the move and can show a legal reply. Tap **Back** to return. **Adjust** opens the scan controls alongside Auto Play, Bot and New game. **Less** closes these controls. |
| Take a break from scanning | **Menu → Pause auto**. Screen sharing stays authorized. Use **Scan now** for a single reading or **Start auto** to resume. |
| Recover from an unclear board or skipped moves | Wait for animations to finish, clear selections and tap **Review**. Use **Rescan** to retry from the preview. |
| Fix a misread | Tap **Edit**, or correct the preview. Choose a piece below the board and tap its square. Use **Erase** to remove a piece. Check orange squares first. |
| Find a different board | **New game**. This starts a fresh hint count on confirmation. |
| Adjust the board area | **Align board** or **Grid**. Drag the grid and resize from a corner. Set the bottom color and tap **Start scan**. **Learn start** can learn a new theme from its standard starting position. |
| Analyze a position by hand | **Manual** in the alignment panel or **Edit** on the practice board. Place pieces or paste FEN and tap **Load FEN**. |
| Move the panel | Drag the move text away from the board. Tap the text to hide an arrow or check the position and replay it. Use **−** and **+** to minimize or expand without interrupting tracking. |
| Bring back a misplaced panel | Tap **Show panel** on the home screen or in the sharing notification. Automatic scans wait while ChessScan is in front. After sharing ends, choose **Start overlay** and approve a new session. |
| End screen access | Tap **×**, **Stop overlay** or **Stop** in the notification. |

For practice without screen sharing, try **Show hint** on the sample mate puzzle or turn on **Auto hints after each move** below the controls. This preference is remembered. Use **Reset** to start a new game, **Undo** to go back, or **Flip** to view the other side.

## How hints work

Each game uses two offline searches. The panel names the source and describes a concrete effect such as developing a knight, escaping attack or giving check.

- Stockfish 19 handles nine of every ten new hints. The automatic search budgets are 380 ms for Stockfish and 400 ms for ChessScan. Manual hints allow 1.1 seconds and 900 ms respectively. Screen capture, waiting for a stable board and startup add time.
- ChessScan independently chooses hint 5, 15, 25 and so on. It checks for immediate mate and searches legal continuations with alpha-beta pruning, extending tactical lines. Its evaluation weighs material, king safety, development, central control and pawn advancement. It may agree with Stockfish. It has a smaller search budget and can miss tactics.
- The count rounds 10% to the nearest whole hint. A game with fewer than five hints normally uses only Stockfish. If the native search is unavailable, ChessScan provides a legal fallback without inventing percentages. Repeating the same full position code, undoing to it or rotating the board keeps its source. Cancelled searches and game-over messages do not count. Practice and overlay games have separate counts.
- Neither search assumes you followed its advice. The next search receives the actual confirmed position, including turn, castling rights, en passant and move clocks. For example, after ChessScan suggests Nc3, playing d4 instead makes Stockfish analyze the position after d4.

### Reading the chances

The bar always reads **White win**, **Draw**, **Black win**, even with Black at the bottom. Its three percentages add up to 100%. They describe the position **before** you make a move. Stockfish estimates results for strong engine play. The numbers can change with search time and cannot predict your personal result.

On a ChessScan turn, the local search finishes choosing a move independently. A verified mate in one gives a definite result. Otherwise, a separate Stockfish check estimates the position, allowing 150 ms in Auto and 350 ms for a manual hint. Missing or invalid estimates leave the bar hidden. At checkmate, stalemate and recognized draws the bar shows the actual result.

## What to check

A screenshot cannot prove game history. The turn may come from a checked king, a recognized opening or a plausible highlighted last move. If unclear, the preview requires a choice. On a sparse board, check orientation carefully.

- Castling starts off for an unfamiliar midgame. Enable each right only if that king and rook have never moved. A recognized standard start or its first one or two moves supplies opening rights.
- If an en passant capture is possible, tap the en passant control below the palette to cycle through the legal targets and **None**. Choose the square crossed by the last double pawn move. Use FEN to supply exact counters or history fields. Earlier repetitions cannot be inferred from a still image.
- The app checks for checkmate, stalemate, common insufficient-material draws and the automatic 75-move draw when the clock is known. No scanner or time-limited search can guarantee perfect recognition or optimal play.
- Auto searches again after a display resize, rotation or three consecutive unclear readings. If the board temporarily disappears, ChessScan retries up to four times, then pauses for review. A blank capture stops scanning immediately. If the skipped moves cannot be verified, tap **Review** or **New game**. Covering part of the board, texture, 3D effects, unusual pieces or blocked capture can interfere. Use manual setup or FEN when recognition fails.

## Installation and privacy

**About** shows the installed version. **View releases** opens the [project’s releases page](https://github.com/BakulBd/ChessScan/releases) in a browser. **Save source code** exports the matching source ZIP.

Contact [Bakul Ahmed](mailto:that.bakul@gmail.com) · [bakul.tech](https://bakul.tech/) · [Privacy policy](https://github.com/BakulBd/ChessScan/blob/main/PRIVACY.md) · [Security and support](https://github.com/BakulBd/ChessScan/blob/main/SECURITY.md)

Opening an image grants access to the chosen item. The app holds the board preview in memory during review. The system picker, browser, document provider or email app can use external services you select.

Install the APK using the same signing identity as an earlier installation if you need an in-place update. A locally generated key may differ from a published release. Allow about 250 MB of free space for installation and initial Stockfish setup.

Android screen sharing runs in a foreground service. **Find board**, **Start scan** and **New game** use a full screen frame to find the board. Auto normally samples the grid. It searches the full screen again if tracking fails or the display changes. Pause scanning before switching to other content. The display output is detached between captures. The app learns piece shapes from confirmed positions in memory for the session. No screenshots are saved or uploaded. No accessibility service is used. The app requests internet access, network state and boot permission for optional archive checks. Screen images never enter that client.

## Maintaining the overlay

Start overlay belongs in both releases. Preserve the compact menu and automatic guidance in future updates. See [the overlay maintenance and regression checklist](OVERLAY.md). The build and tests run `tests/check-overlay.py` to check that the service, permissions and controls are present.

## Source and rebuilding

This is a Linux command-line Android project. It contains the Java app, vector artwork, tests, build scripts and the corresponding Stockfish 19 source. The separate APK contains the neural network and native binaries. Build output, keys and generated files are excluded from the source archive.

Use Linux x86-64 with JDK 21, Python 3, Make, Bash, zip, OpenSSL, curl, SDK Platform 37.0, Build Tools 36.0.0 and NDK 28.2.13676358. Export ANDROID_HOME and ANDROID_NDK_HOME. For other installations, override ANDROID_JAR (API 36 or newer) and BUILD_TOOLS. The scripts fetch and verify R8 8.5.35 and bundletool 1.18.3 if missing. R8_JAR and BUNDLETOOL can point to local copies.

```bash
python3 fetch-model.py "/path/to/ChessScan-Move-Analyzer-1.7.2.aab"
bash build-engines.sh
bash build-play.sh
```

Provide an APK or AAB to fetch-model.py, or run `python3 fetch-model.py` to extract the same network from the official ARM64 release. The network SHA-256 is `1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2`.

Builds go to `build/apk/`. **build-apk.sh** creates ChessScan-Move-Analyzer-1.7.2.apk. **build-play.sh** creates both the APK and ChessScan-Move-Analyzer-1.7.2.aab from the same classes, resources and manifest (app.boardlight, code 12). Both include the same source ZIP. The scripts generate a local signing key unless you set KEYSTORE, KS_PASS and KEY_ALIAS. Back up the private key and credentials securely. Use the registered upload key for existing Play listings.

See [the submission checklist](store/PLAY-CONSOLE.md) and [listing copy](store/LISTING.md). To export the store graphics, install Lato, ImageMagick, Python Markdown and the test dependencies below. Run `python3 store/render-assets.py`. Save approved screenshots under `publishing/screens/` and test output in `build/tests.log`. Use the local publishing helper `python3 publishing/package.py` in the release workspace to assemble the upload folder. Store captures stay outside the app archive.

The app uses the Universal Chess Interface (UCI) to communicate with a separate engine process. The included engine source comes from the [official Stockfish 19 release](https://github.com/official-stockfish/Stockfish/releases/tag/sf_19). The native builds use its NNUE_EMBEDDING_OFF flag so three CPU builds share one set of weights. The engine reads the network from its working directory. ChessScan: Move Analyzer is provided under GPL version 3. See LICENSE and engine/AUTHORS. No warranty is offered.

## Tests

After building the APK, run `bash tests/android/check-archive.sh emulator-5554` with your disposable emulator serial. This installs a separate test package with no network permission and checks simulated archive replies, delayed games, duplicates and disconnect. The fixture uses its own database.

The tests use test-only Python dependencies. Install them in your own virtual environment and run the test suite from this directory. Playback tests use a simulated clock to check delayed answers, manual input during a search, speed changes, pause, undo, repetition and mixed automatic and manual games.

```bash
python3 -m pip install chess==1.11.2 cairosvg pillow
bash tests/run.sh
```

To include the native tests on Linux, build the engines and load the model first. Set QEMU to the absolute path of qemu-aarch64 before running the test script. On Linux x86-64, you can instead set STOCKFISH_BIN to the absolute path of the built x86_64/libstockfish.so. The Java checks count game trees, compare 4,500 positions against python-chess and exercise the image reader on generated boards. They cover orientation changes, special moves, automatic scan stability, incomplete frames, source scheduling and the independent search. The optional native checks exercise Stockfish tactics and resuming after a ChessScan hint. Fixture images are generated under build/fixtures.

The recognition data in `app/src/main/assets/shapes.bin` consists of synthetic contrast features derived from our vector pieces and test renders using the SVG pieces in python-chess 1.11.2 (Cburnett). Run `bash tests/build-atlas.sh` after installing the test dependencies to regenerate it. The release includes the data file and its generator. No personal screenshots are included.

Layout tests follow one game across 13 screen layouts. For additional local captures, set `SCREEN_CASES` to a folder containing images and `screens.txt`. Each line has the format `image.png|w|FEN-placement|b` with bottom color, the first field of FEN, and side to move. A filename alone expects rejection. The screenshot corpus is optional and stays outside the source archive.

## বাংলা নির্দেশনা

**Open image** দিয়ে দাবার বোর্ডের ছবি বেছে নিন। **Hold to compare** চেপে মূল ছবির সঙ্গে মিলিয়ে দেখুন। ঘুঁটি ও কার চাল যাচাই করে **Analyze** চাপুন। **Guide** থেকে ব্যবহারবিধি ও **About** থেকে যোগাযোগের তথ্য পাবেন। লাইভ স্ক্যান শুধু সরাসরি ইনস্টল করা APK-তে আছে।

1. **ChessScan: Move Analyzer** খুলে অন্য অ্যাপের অনুশীলন বোর্ড স্ক্যান করতে **Start overlay → Find board** চাপুন। অন্য অ্যাপের ওপর দেখানো এবং স্ক্রিন শেয়ারের অনুমতি দিন। নিজের বোর্ড ছোট করে দেখাতে **Float** চাপুন।
2. প্র্যাকটিস বোর্ডের সব ৬৪টি ঘর দেখান। **Manual** বেছে নিলে অথবা বোর্ড খুঁজে না পেলে **Start scan** চাপুন। শুরুর অবস্থান বা চলমান খেলায় বোর্ড ও কার চাল তা পরিষ্কারভাবে চিনতে পারলে স্বয়ংক্রিয়ভাবে চাল দেখানো শুরু হবে।
3. যাচাই করতে বললে **Hold to compare** চেপে ধরে মূল বোর্ডের সঙ্গে মিলিয়ে নিন। নিচে কোন রং, কার চাল, কমলা ঘর, ক্যাসলিং ও এন পাসঁর সুযোগ যাচাই করে **Start auto** চাপুন।
4. স্বয়ংক্রিয়ভাবে দুই পক্ষের চাল অনুসরণ করা হবে। প্রতি দশটি নতুন পরামর্শের মধ্যে একটি দেবে ChessScan, বাকি নয়টি Stockfish। আপনার খেলা আসল চাল থেকেই পরের হিসাব শুরু হবে।
5. স্ক্যান থামাতে **Pause auto**, বোর্ড ঠিক করতে **Review** বা **Edit**, নতুন খেলার জন্য **New game** চাপুন। বোতামগুলো দেখতে **Menu** চাপুন। প্যানেলটি খুঁজে না পেলে **Show panel** চাপুন। **Less** চাপলে প্যানেল ছোট হবে। স্ক্রিন শেয়ার বন্ধ করতে **×** চাপুন।
6. **White**, **Draw** ও **Black** যথাক্রমে সাদার জয়, ড্র ও কালোর জয়ের আনুমানিক সম্ভাবনা দেখায়। বোর্ড ঘোরালেও এই ক্রম বদলায় না। এগুলো ইঞ্জিনের অনুমান, ব্যক্তিগত ফলাফলের নিশ্চয়তা নয়।
7. নিজের বোর্ডে **Auto hints after each move** চালু করলে স্ক্রিন শেয়ার ছাড়াই প্রতি চালের পর পরামর্শ পাবেন। নতুন সংস্করণ ও নির্মাতার তথ্য **About** অংশে পাবেন।
8. **Auto Play** অথবা **Menu → Why & tools → Auto Play** চাপলে ChessScan নিজের বোর্ডে দুই পক্ষের চাল দেবে। ঘুঁটি ছুঁলে টাইমার অপেক্ষা করবে। নিজে চাল দিলে সেই অবস্থান থেকে স্বয়ংক্রিয় খেলা চলবে। সময়ের বোতাম চেপে গতি বদলান। **Float** দিয়ে সমর্থিত ফোনে ছোট ভাসমান বোর্ড দেখাতে পারবেন।
9. স্ক্রিন শেয়ারে বোর্ড দেখা না গেলে **Local board** চাপুন। **Paste FEN** দিয়ে অবস্থান আমদানি করুন বা হাতে ঘুঁটি সাজিয়ে **Apply** চাপুন। এখানে প্রতিটি চাল দেওয়ার পর নতুন পরামর্শ পাবেন।
10. **Game review → Example** দিয়ে শুরু করুন। **Paste PGN** বা **Open file** দিয়ে শেষ হওয়া খেলা নিন। **Why?** চাপলে চালটির ব্যাখ্যা দেখা যায়। **Practice this position** থেকে সেই অবস্থান নিয়ে বটের সঙ্গে খেলতে পারবেন।
11. **Bot practice** থেকে নতুন খেলা বা নিজের বোর্ড বেছে নিন। স্ক্যান করার সময় **Menu → Why & tools → Bot** চাপলে স্ক্রিন শেয়ার বন্ধ হয়ে শেষ যাচাই করা অবস্থান থেকে অনুশীলন শুরু হবে।
12. সরাসরি ইনস্টল করা APK-তে চাইলে **Game review → Connect** থেকে শুধু Chess.com-এর প্রকাশ্য ব্যবহারকারীর নাম দিয়ে শেষ হওয়া খেলা আনা যায়। পাসওয়ার্ড দেবেন না। **Disconnect** করলে নতুন খেলা খোঁজা বন্ধ হবে। আগের বিশ্লেষণ মুছতে সংশ্লিষ্ট খেলায় **Delete local review** চাপুন।
