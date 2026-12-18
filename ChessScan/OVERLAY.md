# Live overlay maintenance

Start overlay is a core feature of ChessScan: Move Analyzer. Keep it on the home screen and in both the installable APK and the Play bundle. Future work should improve this scanner and preserve its controls. Float is a separate picture-in-picture practice board.

## What users should see

- Open a permitted practice board, then choose **Start overlay → Find board**. Ask for Android consent before reading the display. **Manual** waits for **Start scan**.
- Begin automatic tracking with the 1.7 compact strip on all display sizes. Show the side, move, piece, source and available estimates for White, draw and Black. **−** and **+** change the panel size. Tap the move to replay the arrow, drag the text to reposition it.
- Keep **Menu** one tap away. It provides **Grid**, **Edit**, **Scan now**, **Pause auto**, **New game** and **Why & tools**. **Less** closes the menu. **Why & tools** retains the explanation, **Adjust**, **Bot**, **Auto Play** and a way back.
- **Show panel** in the active notification or on the home screen returns a misplaced or minimized panel. Keep an open editor intact. Keep the paused state when the display changes.
- Confirm a changed position with stable readings and legal move history before displaying automatic guidance. Discard old arrows and estimates when the board becomes uncertain. Offer **Review** if the turn, pieces or prior moves cannot be established.

## Recovery and limits

A temporary obstruction can clear, and a board can move between frames. Bound full-screen searches, keep ordinary polls within the grid and release the display surface after each frame. Keep controls clear of the board when space allows. A panel covering the crop may briefly hide during capture. A menu over the board should wait until moved or closed. A missing frame must return to visible retry controls.

End access when the user stops sharing, the screen turns off, Android revokes access or the user switches to a local board or bot. Never restart capture silently. A protected screen can be blank or suppress overlays. Offer **Retry**, **Local board** and **Set position** when visible. The app must never inject moves into another app.

## Before a release

1. Run `python3 tests/check-overlay.py` and `bash tests/run.sh`. The first check also runs during APK and bundle builds. Keep the checks aligned with any deliberate control renames.
2. Build with `bash build-play.sh`. Install the APK over the previous version on a test device. Test the signed bundle splits separately.
3. Check consent cancellation, Manual, delayed Find board, legal moves for both sides, flipped boards, takebacks, short replay jumps and a manually confirmed midgame. Verify the fifth independent hint and the next Stockfish reply follow the move actually played.
4. Drag toward all four edges. Test **−**, **+**, **Menu**, **Less**, **Why & tools**, **Adjust**, **Grid**, **Edit**, **Pause auto** and **Show panel**. Rotate in the editor, in the menu and when paused. Repeat with enlarged text and a short screen.
5. Cover and move the board. Try a protected test window. Check that old hints clear and that local practice and the notification’s Stop action end projection. Confirm that stopping sharing leaves no floating window and requires a new consent flow.
6. Refresh the relevant screenshots under `publishing/screens/` and save this release’s test output to `build/tests.log` before packaging. Use only practice positions and test data in store captures.
