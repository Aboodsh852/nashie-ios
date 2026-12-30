# Nashie for iPhone

The iPhone app of «ناشئ وناشئة», a Quran programme for young people: SwiftUI, iOS 17 and later, no third-party packages.
This repository holds the app alone, so that it can be built and pictured on a Mac. The server is not here, and the
address in `project.yml` is a placeholder.

```bash
brew install xcodegen
xcodegen generate
open Nashie.xcodeproj
```

`Widgets/` is the home screen's widget; `Shared/` is what it and the app have in common.

`screens/` are answers saved for the picture test, drawn from an invented term: every name, number and message in them is
made up. `licenses/` holds the terms of the fonts and of three.js. The programme's name and mark are not free to reuse.
