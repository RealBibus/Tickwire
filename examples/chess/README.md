# Chess example

Chess is a separate game on the same TickwireCore engine. It has its own source tree, JAR, launcher,
dedicated server, protocol, two-player lobby and board renderer. It is not a toggle inside the
snake game.

```
build.bat                 once, from the repository root
examples\chess\play.bat   open the chess connection screen
examples\chess\server.bat dedicated server, port 45801
```

`examples\chess\play.bat` opens the chess connection screen. It does not create a server. Start
`examples\chess\server.bat` first on the host machine, enter the printed address, then press **CONNECT**.
The hub opens after connecting; create a chess lobby there.

The hub has three ways to start a game:

- **FIND MATCH** puts you in the server-side matchmaking queue. As soon as a second player also
  presses **FIND MATCH**, the server creates a lobby and moves both players into it. Press
  **CANCEL SEARCH** to leave the queue. Both players must be connected to the same dedicated server.
- **CREATE LOBBY** opens your own lobby; friends join it from the hub list.
- **REFRESH** asks the server for the current lobby list.

In the lobby choose **White**, **Black** or **Random**, choose the **bot difficulty**, then
press **START MATCH**. A lone host gets a bot opponent when the match starts; a second
player joins the lobby and takes the opposite colour.

Rules, search and FEN state live in `src/main/java/tickwire/chess/Chess.java`. Drawing and
input live in `ChessBoardView.java`; the board animates moves, highlights legal
destinations, pulses the selection and glows on check. The server owns the board and
replicates `fen`, `turn`, `phase`, `winner` and `reason` as sync vars.

Help for new players: the lobby shows a one-line how-to-play hint, the match screen has a
contextual status line, and **H** opens the full how-to-play overlay. After a finished
game the room returns to the lobby automatically, and the loser is sent back to the lobby
instead of continuing to play.

Controls: click one of your pieces, then click a highlighted destination square. Right click
clears the selection. The top bar shows whose turn it is and whether it is your move.
