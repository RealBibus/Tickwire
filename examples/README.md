# Examples

Two separate games run on the same engine build:

- `snake/` — real-time snake rules, bot, prediction and launchers
- `chess/` — turn-based chess rules, search, board view and launchers

Each folder is a complete, independent program. It has its own source tree, protocol, UI, client
entry point, dedicated server entry point, play and server launchers. Nothing is shared between
the two games except the `TickwireCore.jar` engine library.

The build produces one JAR per game:

```
TickwireSnake.jar   tickwire.snake.*    client + server
TickwireChess.jar   tickwire.chess.*    client + server
TickwireCore.jar    tickwirecore.*           engine library
```

Build once from the root:

```
build.bat
```

Then start either game:

```
examples\snake\play.bat
examples\snake\server.bat
examples\chess\play.bat
examples\chess\server.bat
```

The clients never create a server. The play launcher only opens the connection screen; the
dedicated server is started separately with the server launcher.
