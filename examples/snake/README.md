# Snake example

Standalone snake game on the TickwireCore engine.

```
build.bat                 once, from the repository root
examples\snake\play.bat   open the snake connection screen
examples\snake\server.bat dedicated server, port 45800
```

`examples\snake\play.bat` opens the snake connection screen. It does not create a server. Start
`examples\snake\server.bat` first on the host machine, then enter the printed address on the connection
screen and press **CONNECT**. The hub opens after connecting; create a lobby there.

`examples\snake\server.bat` runs a headless snake server with no local player. It never starts a match by
itself.

Game code lives in `src/main/java/tickwire/snake/`: rules (`SnakeState`), the bot
(`BotBrain`), prediction and render math, plus the `SnakeMain` and `SnakeServer` entry
points.

Controls: arrows/WASD turn, K push-to-talk, Esc menu, Tab panel.

Lobby host settings: field size, cells per second, tick rate, subtick input, walls and
self-collision. **Self · safe** lets a snake pass through its own body instead of dying
(default); **Self · lethal** restores the classic behaviour.

Build, run and test from the repository root with the standalone launchers.
