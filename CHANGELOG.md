# Changelog

All notable changes to this project are documented here.

## [Unreleased]

### Fixed

- README: the app calls 86 paths of the server, not 69, and the unchecked number of test files is gone.

- **An alarm that is still going on is announced however old it is:** a phone that was away for more than 15 minutes, or whose clock runs ahead, now gets one notice, with the time it happened, for each raised alarm that nobody has acknowledged and that has not ended.

## [0.8.2.3] - The watch hears the answer and the home Wi-Fi is yours to mark

### Added

- **My home Wi-Fi** (Settings): mark the networks that are yours. The session is only copied to the home address on one of them, and once one is marked any other Wi-Fi counts as away.
- **The watch is told what happened with its confirmation:** done or not done (phone locked, server refusal, alert no longer valid). It needs a watch app that shows it.
- **The proof-of-identity dialog says which order is waiting,** in the eight languages.

### Changed

- The test counts and figures of the README match what runs now.
- **A password being typed survives a rotation of the phone.** It stays in memory only and is forgotten when its field is closed.

### Fixed

- **An unknown battery state, phase or problem is said as unknown,** not as another one.

## [0.8.2.2] - Honest screens, a background watch that stays on and safer sign-out

### Fixed

- **The version code check fails when the published version cannot be read,** instead of passing.
- **The weather map speaks your language,** can be zoomed and names its slider for the screen reader.
- **Signing out is immediate** even when the server does not answer, and opening the panel of a node leaves no session cookie behind.
- **Secrets on screen:** the typed password is no longer saved with the screen, and the second-factor key and recovery codes are hidden from the recent apps even with the lock off.
- **The watch drops an alert** whose alarm was confirmed or closed somewhere else.
- **Addresses:** `HTTPS://` in capitals is accepted and a port written inside the address is used.
- **Energy screen:** figures of another selection are no longer shown, and a failed reading can be tried again.
- **An update the machine no longer knows about** ends as unknown, with a new check, instead of a bar that never moves.
- **Screen readers** announce the messages of the panels and the state of each node; the dynamic-DNS token has the eye to show it.
- **Wording:** a few fixed words are translated and the German word for disarming is the same everywhere.
- **An order is sent once:** arming, disarming and the other orders are no longer sent twice when the screen changes while they are on their way, and a reading that began before an order no longer undoes its answer.
- **The screens do not say more than the server said:** until a first reading the state shows as unknown, a failed reading keeps what was there, and a lost answer says that the outcome of the order is not known.
- **After confirming the password** the action that was waiting is done again as it was, and signing out leaves nothing of the session behind.
- **What your user may do** is asked again until the server tells it, and a new session cookie is kept whoever received it, the background watch included.
- **A server that answers with errors** counts as not answering: the bar says it, and the other address of the house is looked for again and again.
- **The background watch** tries the trusted phone before it gives up on an ended session, and starts again after the app is updated.
- **Arming without the perimeter check** says that the check could not be made and asks you to confirm.
- **Home screen widget:** it follows the changes of mode and says when it was read.
- **Camera picture:** when no new picture arrives it says that the image has stopped.
- **Smaller ones:** picking a saved server keeps your two addresses, a third panel field is taken out of the first, an update that cannot be installed is not called up to date, the battery panel asks for the serial number again, and a trusted phone the server did not remove is said.
- **A radar sensor that stopped answering has its warning** on the node health page and in the alarms.
- **The background watch follows the phone with the app closed:** it asks the address for home or for outside, and the other one while nothing answers.
- **Opening the app no longer turns the watch off:** only signing out or the switch stops it.
- **A server that stops answering is said:** the bar turns amber with the time of the last reading, and the armed state is marked as old data.
- **Saving a node over Bluetooth changes only what you choose:** the connection and the address are sent only when you pick them.
- **Android 17:** the app declares and asks for the local network permission before it talks to the server of the house.
- **Sample data:** the tests and examples use invented names and addresses.
- **Screenshots in the README:** pictures of this repository running on made-up sample data, with a caption in each of the eight languages.
- **Tried on the bench:** a node set up from the phone over Bluetooth; the README and the manifest say so.
- **What has been proven on real hardware:** the manifest says bench evidence; push notices and the solar batteries with their cells are stated as proven on a real phone, and the Bluetooth set-up of a node is no longer listed as in use (not confirmed against a node).

## [0.8.2.1] - The app lock counts the time the phone sleeps

### Fixed

- **The lock of the app counts the time the phone sleeps:** it used a clock that stops then, so an app left for hours could open, or take a sensitive action, without asking for the fingerprint or the PIN.

### Added

- Workflow `Release APK starts` (`.github/workflows/release-smoke.yml`, with `tools/release_smoke.sh`): builds the release APK, signs it with a throwaway key made in the run, starts it twice in an emulator and fails when the app closes. It runs on pull requests that change the app or its build, and by hand. No release key is in it.

### Changed

- **The workflows that fetch other repositories try a failed clone again:** up to three attempts with a short wait, so a network hiccup no longer turns the run red. The main workflow is generated again from the shared template.

- **The pictures of the app are taken again:** they showed earlier screens; they are the app in an emulator against a server started for the purpose, with no private data.

## [0.8.2.0] - Sign-in on the home network works again, stricter version of live notices and more tests

### Fixed

- **Signing in to a server on the home network works again:** version 0.8.1.8 and 0.8.1.9 were published refusing plain HTTP, so an installation that serves `http://` could not be reached and the app blamed the Wi-Fi. The published build allows plain HTTP again, only to a private IPv4 address as before (a host reached over https is still refused over http); an HTTPS-only build is made with `-Parmor.cleartext=false`. The emulator jobs now sign in with the build as published.
- **The sign-in says why it cannot reach the server:** unencrypted connections refused by the build, a server already used over https, a failed https connection or a refused port each have their own message, in the eight languages, and the message for no answer no longer suggests only that you are away from your Wi-Fi.
- **A live notice whose version is not a whole number is ignored:** the version was read with `toLong()`, which cut 1.5 to 1 and turned a huge number into the largest whole number; only a JSON whole number is taken now, with a regression test.

### Tests

- 49 new deterministic unit tests for the gaps of the energy accounting (the limits of each unit, figures that are missing, not numbers or not finite, the layout of the bars, the selector and its labels, answers that are not what they should be) and of the notice levels (the exact minimum, critical alarms and the panic button, muted and grouped events, the lines of the history, the memory of the events already told with its limits of age and capacity, and the gaps between two looks at the server).

### Changed

- **The code files carry the header of authorship:** the name of the repository and the path of the file, the author with the mail and the licence, in the comment style of each language (comments only, no change of behaviour).
- The name and e-mail of the author are now in the file headers and at the start of the README.
- The build now measures the coverage of the unit tests of the debug build (JaCoCo of the Android plugin): the totals are printed in the log of the build and a report per file is written to `app/build/reports/coverage/test/debug`. No floor is set yet.

## [0.8.1.9] - Words and help for a cell that balances too long

- **A cell balancing for too long has its own words and help** (`solar_cells_balancing_long`), in the eight languages.

## [0.8.1.8] - HTTPS only by default, watch confirmations need the phone unlocked and battery make in watch warnings

- The README in the eight languages states the current number of unit tests.
- Figures of the repository structure refreshed.
- **Plain HTTP is refused by default:** the normal build now talks only HTTPS (the system authorities, plus the pin of the installation paired with the QR code); the old behaviour is a bench build made with `-Parmor.cleartext=true`, which the emulator jobs use for their test server. Until the HTTPS profile of the installation is proven, an installation that is still plain HTTP needs that bench build.
- **A confirmation sent from the watch asks for the phone to be unlocked:** while the phone is locked and "Confirm alarms only with the phone unlocked" is on (it is by default), the phone does not acknowledge the alarm and the alarm stays open to be confirmed on the phone. This replaces the known limit noted before. Before Android 12 the system cannot ask for the unlock on the Confirm action of a notice, and the app does not try to hide other windows there; both stay as they were.
- A test of the battery service state no longer fails at random: it now waits for the order call to close before checking that the screen is not busy.
- **The warnings of the battery service mode that go to the watch name the make of the battery:** when the server says the make of the battery of the session, the group in the text of the alert reads "node/group (Pylontech)"; with no make, or an unknown one, the text is as before. The text is written by the phone, so the watch contract does not change and no new sentence needs translating.

## [0.8.1.7] - Notice levels per phone, quieter voice and every inverter at a glance

- **Notice levels (1 to 10):** Settings lets each person choose the minimum level this phone is told about, or follow the server's; events under it stay in the history without a notification, repeated alarms arrive as one summary with their counts, and critical alarms and the panic button always notify. Needs a server with notice levels.
- **The voice keeps hidden text to itself:** with the text of the notices hidden on the lock screen, the voice of the alarms says only that there is a new notice, in the language of the app.
- **Every inverter at a glance:** the Solar screen opens with each inverter's mode, the finer mode it reports, its AC output and the voltage and current of each panel field, and bypass is highlighted wherever the reported mode is shown. Display only.
- **No workflow runs on a timer any more:** the scheduled triggers (and the notice sent to the central dashboard, where there was one) are removed, so GitHub Actions only works on the software of this repository when it changes or when a person starts it.

## [0.8.1.6] - Battery maintenance mode on the phone, notices to the watch and updates from your own server

- **The contract copies in the app carry the move of a battery, the conflict of serials and the reserved key:** the data classes and readers now have the cases `move_out` and `move_in` with `link_session_id`, the outcomes `moved_out` and `moved_in`, the question `serial_conflict`, the `synthetic` flag of a key made up by the owner (prefix `SYN-`), and the table of phases used by the tests is the shared one.

- **The watch is told of every event of the battery service mode:** while the option of the watch is on, the phone follows the sessions of the mode (in the background watch and whenever the screen reads them) and sends the watch an alert for each event, written in the language of the person and never asking for a confirmation: a session opened, closed or cancelled, a question of the node waiting for an answer, a new battery to register, a serial, count or voltage that does not match, the time over, a group that stops reading because of the maintenance, an order that was refused, and the alarm for a cut in the chain of a group, which is the strongest. Each one has an id that starts with `svc-`, which is how the watch raises its notification (soft for every event, stronger for the questions and the time over, the strongest for the cut); nothing in the shared message contract changed. Switching the option off and on again does not tell what changed in between.

- **Battery maintenance mode, from the phone:** a new screen in the More menu (administrators and operators) to take a module out of a battery group, change it, add one or move one to another group, with the node and the server knowing about it so the group that stops reporting is not taken for broken. You open a session for a group by choosing the battery from the list or by reading its sticker with the phone's camera (the code scanner the app already uses for pairing, so no new permission or library); the screen follows the phases of the shared table step by step (switch the group off, take it out, change cables, switch on, check), warns before anything is touched (current flowing, the master taking the whole group's communication with it, the chain cut and how many batteries stop being read, the bridge of the communication cable, the voltage when it goes back), guides the removal of the master, answers the questions of the node (new serial, a missing one, a different count or voltage, the cable, the time) and shows the serials expected against the ones seen. The two stickers are checked (the one on the battery and the one on the slot, whose position is the bus address), and nothing blocks if they do not match. A new battery is registered only by reading its sticker, never typed, and two batteries with the same serial are a conflict: none is registered. Moving a battery between groups or nodes is two linked sessions (take it out of the first group, add it to the second by reading the same sticker again). The reminder for a session past its time shows on the screen once an hour and is never an alarm of the phone. The book of batteries by serial number shows the history of each one; a battery without a readable serial uses a key the owner makes up with a reserved prefix. The alarm for a cut in the chain of a battery group now opens this screen. All of it in the eight languages, with tests of the phases against the shared table, the two sticker codes against the shared vectors, the rules, the book and the orders.

- **The shared contracts in the app are current again:** the copies of the data classes, readers and ports now carry the messages that change the settings of a battery port of a solar node, so the checks against the shared contract pass; the tables of alarm codes and of alarm facts are the ones of the shared contract again, with the alarm for a cut in the chain of a battery group.

- **Updates from your own server, without GitHub:** when the app connects and the server holds a newer version of it, it says so; it downloads and installs only when you press the button, and only a file with the announced SHA-256, a higher version code and the same signing certificate as the installed app. A newer watch app held by the server can be passed to the Wear OS watch, whether or not the watch alerts are on,, which checks it again and installs it when you press there. The updates from GitHub stay as they were. The server has this switched off until an administrator turns it on. Not tried on a phone or a watch. iPhone apps cannot be updated this way: the system does not allow it.

- **More of what the solar node reads is shown:** the chemistry and nominal voltage of a battery port, with its cells judged by that port's own limits instead of those of LFP; the console port, date of manufacture and own clock of a module; a maker written in the node's settings; which way the power flows at the grid and each phase of a three-phase inverter. In the eight languages.

## [0.8.1.5] - Safer lock screen notices and the new fields of the solar system

- The copy of the shared contract is the current one (the finer mode and output current of an inverter, the grid direction, the history of a battery), and the solar screen's own reader is now tried against every valid solar message of the shared examples.
- The CI fetches the sibling repositories from the server and the owner it runs on, so it also works on a copy of the ecosystem hosted somewhere else.
- **A touch given through another app does nothing:** while another window covers the app the touch is ignored, and from Android 12 other apps cannot draw over it. On by default, with a switch in Security.
- **The phone's PIN, pattern or password is asked before the sensitive actions** also on a phone with no fingerprint or face (before, only with them). A person who had switched it off keeps it off.
- **An authority installed on the phone is no longer trusted:** HTTPS is checked against the system's authorities, and the installation's own through the QR code of Studio, which also covers the node panel inside the app. A server with its own authority that was never paired has to be paired again. Plain HTTP stays limited to addresses of the home network. The bench (debug) build still trusts installed authorities.
- **What an inverter measures and never an invented zero:** the detail of an inverter shows the mode the unit reports (bypass, eco, hybrid...), the grid with its voltage, current, power and frequency, the output current, the battery power it reports and a third panel input, and marks a panel current worked out from power and voltage as calculated. The numbers an equipment does not have (`not_reported`) are read as missing and shown as —, with a line naming them.
- **Every temperature sensor of a battery module with what it measures** (BMS board, each group of cells, MOS) with its state when it is not Normal and the lowest and highest of its cells; the hardware the shared rules tell from the model and the serial number (year, plant, revision, board, exact chip, cells in series); and what is wrong with the mix of a stack. In the eight languages, with a unit test.
- **The chip of a battery module by its name:** the details of a module show STM32F107, N32G455VEL7 (serial E2/C3) or TM4C123BH6PZI7 (US2000B, US2000 Plus and US3000A) instead of "old chip"/"new chip", in the eight languages; the contract copy accepts `chip: "tm4c123"`.
- **A very short solar view for the watch:** while the watch option is on, what the Solar screen reads is sent to the watch (where the house is fed from, panel power, energy of the day, battery; one line per inverter when there are several). It is also sent with the app closed or on another screen while the background alarm watch is on: the equipment is then read at most once every five minutes and only while the watch option is on (the view lives ten minutes; with the watch looking every ten minutes, or the phone dozing, it can be missing for a while). Without the background watch it follows the Solar screen only. Examples and old readings are not sent. Not tried on a watch.
- **An inverter says where the house is fed from and shows both sides of it:** grid in bypass, solar, solar and battery, battery or output off, with the configured output priority; voltage and frequency of the grid input and of the AC output; each panel field with volts, amperes and watts, the panel total and the energy of the day. What the unit does not tell is a dash. Display only; nothing is written to an inverter. Not tried on a phone.
- **The Solar screen shows everything the equipment tells:** for an inverter, its serial number and firmware, DC bus, system totals and parallel units, settings, factory values, options, accepted charge currents and the battery as it hears it; for a battery, the modules that stopped answering, the MOSFET switches of the BMS, the cells being balanced and what the first battery counts of the stack, and every word of an event of its log. Only what was said is shown. In the eight languages. Not tried on a phone.
- **Every PIN and password field has an eye:** the PIN of the arming-mode and confirmation dialogs, the voice key and the password of the security screens can now be shown and hidden again like the sign-in fields, with the label in the eight languages. One shared field (`SecretField`) does it, a unit test fails when a hidden field without an eye is added, and a new check (`tools/check_password_eye.py`, run by its own workflow) does the same in CI.

## [0.8.1.4] - Lock screen and recent apps privacy, false alarm marking, battery alarms and notices, energy accounting and the language of messages

- **A notice can keep its text off the lock screen:** a new switch in the notice settings (off by default) makes the notice show only that a new one arrived while the phone is locked, with the text and the picture of the camera shown once it is unlocked. In the eight languages. Not tried on a phone.
- **An alarm can be marked as a false alarm** from its detail, and the mark taken back (it asks first), as in Studio; operators and administrators. In the eight languages. Not tried on a phone.
- **A locked app is not shown in the recent apps:** while opening it asks for the lock of the phone, its miniature is hidden (before Android 13 this also refuses screenshots). Not tried on a phone.
- **The copied VPN configuration is marked as sensitive and removed from the clipboard** after 60 seconds, as on the iPhone. Not tried on a phone.
- **Known limit:** a confirmation sent from a watch does not consult the option of confirming only with the phone unlocked.
- **A fault of the electronics of a battery counts in the alarm banner and in the counter of alarms:** it is no longer kept to the discreet battery mark, whatever the server says (a battery notice for anything else stays discreet). No new phrase, so the eight languages are unchanged.
- **Messages that came out in English are now in the language of the app:** the refusal of plain http, an answer of the server the app does not understand and the unknown error of the update check. In the eight languages.
- **The live channel and the photos and videos of the library use the same certificate rules as the rest of the app:** the paired certificate and the https seen before apply to them too, and no redirect is followed. A video is now fetched into a temporary file of the app (up to 200 MB) and played from there. Not tried on a phone.
- **Today's widest cell gap says where it came from:** under a battery, the time, module and cell of both ends of the widest gap of the day, and the readings the server left out of it (the last five) with the reason, as in Studio. Read only: the day is started again in Studio. In the eight languages. Not tried on a phone.
- **A discreet battery notice no longer counts as a waiting alarm:** what the server marks as `quiet` (a new battery notice, one already told or a silenced battery) makes no alarm banner and is not in the number of the Alarms tab or of the start screen; its card says which of the three it is, without the colour of its severity, and the Solar card of the start screen carries a mark while one waits. The same as in Studio. In the eight languages. Not tried on a phone.
- **The energy accounting offers the declared installation:** besides each total and each source, the selector offers every battery group and every inverter declared in Studio, and the batteries and inverters nobody owns, with what the server recorded for them. With nothing declared, or on an older server, the choices are the same as before. In the eight languages. Not tried on a phone.
- **The energy installation and the silenced batteries are shown, read only:** a section of the Solar screen says since when the saved installation counts, its warnings, each inverter with its principal and backup paths, each battery group with its sources and the inverters it works with, what is heard and nobody owns, and compares on request the inverters with their groups over seven days. The batteries and modules that were silenced are marked and listed, with since when and who; they are silenced and the installation is changed in Studio. An older server says so or shows nothing. In the eight languages. Not tried on a phone.
- **An energy accounting section in the Solar screen:** what a battery, a stack, an inverter or a grid meter took and gave, period by period (last hour to last year, by hour, 6 hours, day, week or month), as bars of what was given above the line and what was taken below it, against the period before, with how much of it readings covered, a warning when it is partial and where each figure comes from (added up from readings, the equipment's own counter or estimated). A figure nobody reported is a dash, never zero. Read only, asked of the server only while the section is open; an older server says so. In the eight languages. Not tried on a phone.
- **The solar screen says how long a battery has left, what the dongle reader does and how the cells were at the last full charges:** the time until full or empty at the current of now (marked as an estimate, not said while it rests or when the battery does not give its charge), the state of the reader of an inverter's Wi-Fi dongle (listening, connected, or why it does not listen) and the mean gap between cells at each battery's last full charges. Read only; an older server shows nothing of the last two. In the eight languages. Not tried on a phone.
- **The cells a battery is balancing are marked:** each cell the battery says its BMS is balancing (`cells_balancing`) has a dashed outline and a mark by its number, and the spoken description says it; nothing is marked when the battery does not say which. In the eight languages.
- **The long balancing warning labels its minutes:** the detail of the alarm of a cell balanced for too long says how many minutes, in the eight languages.
- **The solar screen says when the server is refusing a battery stack's readings:** it names the node and the equipment and gives the server's reason, instead of the stack only looking old or absent. An older server, or an account that may not ask, shows nothing. Not tried on a phone against a refusing server.
- **The solar screen shows what the equipment counts:** the energy of the panels and of the load (today, month, year and total) that an inverter counts, and what a battery stack says of itself with its recommended limits and modules asleep, each only when said.
- **A battery that does not answer its data sheet is said so:** as in Studio and on the node's panel, a module whose cells are read but that says no model, capacity or history, in a stack where another does, carries a line about it.

## [0.8.1.3] - Battery states and makers, one notice per battery problem

- **A refused pause of an armed panel says why:** a node that guards answers `busy_guarding`, shown in words.
- **A battery problem is not notified twice:** alarms the server marks as told before (or silenced) give no notification; a fault of the battery management system always does.
- **Impossible battery figures are told:** the battery view says which figures were left out of the reading.
- **Batteries say what is wrong and with which one:** a fault of the battery's electronics (SysError, cells it does not read), its protections or alarms and its notices, with the cell and the battery's own word; cells that are not read no longer count as the lowest of the pack.
- **The manufacturer** of each battery, module and inverter is shown, saying when it was deduced from the protocol or model.
- **The shared tools read the output of processes as UTF-8:** `tools/status_lights.py`, `tools/sync_manifests.py` and `tools/universal_readme_check.py` are the current copies; on Windows a character outside the code page no longer breaks a check.
- **Serial number and chip of each battery:** the details of a battery module show its serial number, its chip (new, old or cannot be told, as the node tells it), its Board, specification and versions. It needs a server and a solar node that carry them. Tested only with invented data.
- **The emulator tests draw on the main thread, as a phone does:** they use the current Compose test rules, so a state published by a worker thread (the answer of a sign-in) is no longer applied to the views from that thread, which could close the app of the test run while it was being destroyed. A phone was not affected. A new test keeps it so, and the emulator runs now print the first error captured while drawing.

## [0.8.1.2] - Solar history charts in folding sections

- **Charts of the solar equipment, as in Studio:** the Solar screen draws the history the server keeps of the whole bank, of each pack, of each battery and of its cells (voltage, current, power, state of charge, temperature, highest and lowest cell and their difference) and of each inverter (sun and consumption, its battery and the grid), over 1 hour, 6 hours, 24 hours, 7 days or 30 days; touching a chart reads that moment. One small chart per cell can be asked for, and a cell in fault pulses there too.
- **Sections that fold away and stay that way:** every group of charts and every chart can be hidden, and the phone remembers it, as it now does for the list of cells; nothing is asked of the server for what is folded.

## [0.8.1.1] - Whole battery totals

- **A stack whose batteries have not all said their capacity is totalled whole:** when every battery of a stack that told its full capacity told the same one and no two name different models, the others count as those, and the capacity carries an approximately-equal sign; this also corrects what an older node adds up. With different capacities or models nothing is assumed.

## [0.8.1.0] - Every battery cell, a clearer Solar screen and node panels on an origin of their own

- **The shared project tool is the current one:** the copy follows the shared repository, which now knows the new solar panel node.

- **Node panels on an origin of their own:** opening a panel through the server now asks for a one-use ticket (`POST /api/v1/admin/node-panels/{id}/ticket`) when the server serves the panels from a second origin (`panel.separate_origin`), and asks for the password again when the server wants it from outside. With the option off, or an older server, the panel opens as before. The ticket is neither kept nor shown.
- **The test count of the repository structure is current:** it follows the tests of the solar screen.
- **The copy of the shared validator is current:** `tools/armor_ci_validate.py` now also checks with `node --check` that the scripts served to a browser parse, in a repository that has them under `panel/` or `public/`.
- **Every cell of a battery is shown again:** the cells were laid out in four fixed columns of one line each, so from the tenth cell on the voltage did not fit on narrow phones or with a larger font and was cut off (a 15 cell Pylontech module showed nine). The cells now take as many columns as fit whole, with 15, 16 or any number of cells.
- **A clearer Solar screen:** each module has its state in icon, word and colour, every cell with its voltage and bar, the highest and lowest cell, what is wrong in words, and a summary of all the batteries. A fault pulses softly (once a second, never faster than twice), and stays still when the phone is set to reduce motion. The levels are in a settings file inside the app; the absolute voltage of a cell is only judged for lithium iron phosphate batteries (Pylontech, Pytes).

## [0.8.0.9] - Certificate chain pins, a verified update hash, safer Bluetooth set-up and watch alert targeting

- **The app starts again on phones where it closed at launch:** the release build removed the constructor that WorkManager (brought in by the widget library) needs to open its database, so the app stopped before showing anything with "Failed to create an instance of androidx.work.impl.WorkDatabase". The shrinker rules now keep that class and the constructors of the generated databases.

- **The structure generator can write a figure read from the code:** `tools/make_structure.py` resolves `{{fact:NAME|LAST}}` in the descriptions of `docs/structure.json` where the documentation tools are next to the repository, and writes LAST (the figure it had when last written) everywhere else, so a repository still builds on its own.
- **The Security and Updates lights of the Project status table follow the evidence ceiling:** they cannot be above what the Hardware row may show for the evidence of the manifest, and Security is never green; the rows that were higher are now orange in the eight READMEs, and `tools/status_lights.py` is the new shared copy.
- **The file tree of the README is drawn from the structure source:** the text tree in the eight READMEs is generated from `docs/structure.json`, the file that also draws the picture, so the two cannot disagree; it states the current count of 565 unit tests.
- **The Architecture picture rounds its coordinates to two decimals:** the legend positions no longer carry floating-point noise such as 399.9999999999999, so `make_architecture.py --check` gives the same answer on every machine; the shared tool is the one of ARMOR-COMMON.
- **The shared tools of the manifest and the status lights gain an opt-in strict check of the evidence:** `sync_manifests.py` and `status_lights.py` take `--strict-evidence` (off by default; `ARMOR_STRICT_EVIDENCE=1` switches it on for `armor_ci_validate.py`).
- **The manifest says simulator evidence until the record of a test on real hardware is kept:** it said bench with no record, so the Hardware light goes down to orange in the eight READMEs (a person raises them again with the record).
- **Certificate chain check for servers paired from now on (pins.strict_chain):** when a server is paired, the app also keeps its certificate, and later connections are accepted only if the chain they present leads to that certificate, signed link by link, and not just because a key matches. A switch in the server settings, on by default, turns it off; servers paired before keep working with a notice in the app until they are paired again.
- The phone keeps its own copy of the watch alert contract and checks its limits, paths, confirmations and messages against it; the contract also lists the `bindSender` setting of the Wear OS app.
- **Alerts for the watch go to the watch app that declares itself, not to any connected device:** the phone app declares a capability, looks for the capability of the watch app among the reachable nodes and falls back to the connected nodes only when no node declares it. The identifier of the app is not changed; it has not been run on a real watch.
- **The Confirm action of an alarm notice asks for the phone to be unlocked (Android 12 and later):** from the lock screen, confirming an alarm now needs the phone unlocked. A switch in the notice settings, on by default, turns it off.
- **Bluetooth set-up sends no password over a link that is not paired:** before signing in, creating the administrator or saving the configuration of a node, the app starts the pairing and waits for it, and refuses to send the secrets if it does not happen. A switch on the set-up screen, on by default, turns it off.
- **A lock check that could not be shown on a phone that has a lock no longer opens the app or the action:** only a phone with no screen lock at all passes without being asked; otherwise the person is told to try again.
- **The update checks the SHA-256 that the release publishes for the APK:** the downloaded bytes are hashed while they are written and a file that does not match the published digest is deleted and refused before it is looked at as a package (a release that publishes no digest is checked as before: package name, version code and signing key). Tests cover reading the digest and the comparison.
- **A saved certificate pin now needs a real chain:** the pin counts only if the certificates from the leaf up to the pinned one are each signed by the next and in date. Before, a chain that merely held the pinned certificate was accepted, so someone on the network could put a certificate of their own in front of a copy of the real one. Servers that were already paired keep working with their saved pin; a chain sent in the wrong shape is refused. Tests build the forged and the genuine chain.

## [0.8.0.8] - Quick Settings tile, widget, QR sign-in, saved servers and live notices

- **The alarms on a Wear OS watch, off by default:** a switch in the settings of the voice of the alarms ("Mostrar las alarmas en el reloj", in the eight languages) sends the notices the person would see to a paired watch that runs ARMOR-WATCH, through the Data Layer: only the title and the text (cut to 60 and 160 characters), a severity (critical stays critical, high becomes warning, the rest info) and, for a notice that knows its alarm, a request for confirmation; a notice the person chose to hide is not sent, and the alarm of the duress PIN never reaches the phone's notices. The confirmation that comes back from the watch is acted on only for an alert the phone sent in the last minutes (two at most for the lesser ones, ten for critical), once, and with the session the phone keeps, as the action of a notice does; then the watch is told the alert is over. Messages are checked strictly (type, version, id). Tested on a computer against the contract of ARMOR-WATCH (`WatchRelayTest`); it has never run with a real watch. The iPhone does not pair with a Wear OS watch: ARMOR-IOS-CONTROL has the same option for an Apple Watch (WatchConnectivity and the Apple Watch app of ARMOR-WATCH).
- **A tile of Quick Settings and a widget of the home screen show whether the system is armed:** both read the mode from the own server with the session the app keeps (the tile when the panel opens, the widget every half hour) and say armed, disarmed or no data; a touch opens the app. They only show: neither can arm, disarm or acknowledge anything, since both can be touched with the phone locked. The person adds them on purpose from the panel or the widget list; nothing is shown before. One phrase and the description of the widget in the eight languages.
- **The phone can tell the server whether it is home, with only a word:** a switch per person (off by default, apart from the reminder on leaving) makes the phone send `home` when it enters the circle around the saved place and `away` when it leaves it (`PUT /api/v1/presence/me`, behind the server option `presence.by_user`); the circle is the one of the reminder, the place never leaves the phone, the word is refused locally if it is anything else, and a refused or unreachable call is only tried again at the next change of side. Two phrases in the eight languages.
- **A notice about a camera can carry its picture, taken from your own server:** a switch in the notice settings (off by default) makes the phone, when a notice names a camera, show the notice at once and show it again, quietly, as a big picture made from the still picture of that camera (`GET /api/v1/cameras/{id}/snapshot` with the saved session, at most 1.5 MB, shrunk to about 1024 pixels, only if the bytes are a JPEG or PNG). The picture never goes through the push service of Google, nothing is kept, and without a session, an operator role or an answer the notice stays as it was. Two phrases in the eight languages.
- **A notice about a camera offers to open it:** a camera that stopped answering carries the action "Open camera", and the app opens on the Cameras place with that camera in full screen once the person is signed in and the camera is known (a camera that is not in the list is dropped after the list loads). The id is checked before it is held. The photo in the notice and the deep link from other places are still to come. Tests of how the camera is read from the push and which ids are accepted; one new phrase in the eight languages.
- **The sign-in reads the QR code that sets up the app:** a button scans the code Studio shows (the address of the installation, the fingerprint of its local authority and a code of one use that lives five minutes; no password, no session), asks the server for the same two facts with the code, and only when they agree fills the address, drops the away address of the one before and asks for the user and the password. The fingerprint is waited for by that connection: a chain that holds exactly that certificate pairs its key, so a private authority needs no installing on the phone; it never refuses a connection by itself. Tests of the text of the code, the agreement with the server's answer and the pairing; four new phrases in the eight languages.
- **The unsigned APK built by Actions and the APK signed on the maintainer's machine are checked against each other:** `tools/apk_artifact_check.py unsigned` refuses an artifact whose hashes, version or commit do not match the clean checkout that is about to be signed, and `signed` refuses a signed file whose contents (every entry outside the signature) are not those of the checked build and prints its SHA-256 for the release notes; the manual APK build runs the tests of the checks. The key still never leaves the maintainer's machine, and Actions still builds twice and compares the two builds.
- **The sign-in offers the servers whose session is kept on the phone:** above the address fields there is a row with each server the person has signed in to (the house, a workshop, a client), the one in use marked, and one touch fills its address, drops the away address of the one before and tries the session kept for it, so going back to a server does not ask for the password again; a session the server refuses is forgotten for that server only. The row is not shown while no session is kept. Tests of how a server is written, the fields it fills and the list offered; two new phrases in the eight languages.
- **The vault keeps the session of each server, not only the last one:** the sessions of several installations (the house, a workshop, a client) are kept at once, each sealed with the key of the phone and given back only to its own server, so going back to one of them does not ask for the password again while the server still honours it. Signing out forgets only the server in use; the old single place is still read. The selector of servers and the sign-in by QR come next. Tests of the vault.
- **A notice from the push can acknowledge its alarm:** when the push names the alarm (`alarm_id`), the notice carries a "Confirm" action that acknowledges that alarm with the session the phone keeps, without opening the app, and takes the notice away when the server accepts; tapping the notice still opens the app. The id is checked before it is used. Tests of the notice and of the id.
- **A reminder when the phone leaves home with the alarm disarmed, off until the person turns it on:** My account has a switch and a button that saves the place the phone is in as home; the app then watches a circle of 150 m around it (Google Play services geofencing, also after a restart) and, when the phone goes out of it, reads whether the system is armed and says so in a notice ("Arm the alarm?", or "Check the alarm" when the server cannot be read, so a failure is never silent); a second reminder waits 30 minutes. The place stays in the preferences of the app and is never sent to the server. Needs the location permission, also in the background, which is asked for only when the switch is turned on. Tests of the decision, in the 8 languages.
- **The words and the facts of the five alarm codes of the energy balance are in the app, the same as the shared tables:** the copies of the table of alarm codes and of alarm facts are brought up to date with ARMOR-COMMON (`grid_export_unexpected`, `meter_mismatch`, `consumption_appliance_stopped`, `consumption_standby_high`, `consumption_phase_down`), in the 8 languages.
- **A hidden panic gesture, only while the server offers it:** a long press on the logo of the top bar, or five quick touches on it inside three seconds, asks the server for the silent duress alarm of the signed-in person (`POST /api/v1/alarm/panic-gesture`). The app listens for it only when the session says the administrator turned on the option `client.panic_gesture` (off by default) and the person may operate; nothing shows, sounds or vibrates whatever the answer, the route leaves no line in the diagnostic report, a 404 (option turned off since) makes the app forget the gesture, and a lost connection is tried once more after two seconds. Tests of the touch counter, the session fact, the silence, the viewer and the 404.
- **The app follows the small live notices of the server:** while it is on screen it keeps the WebSocket `/api/v1/events` open (OkHttp, the session cookie in the request, reconnecting after two seconds and doubling up to a minute) and a notice (an alarm, a device, a solar device, a network node or a design changed, with only its type, id and version) makes the screen read that area again at once; a burst is one read, and while notices arrive (one in the last minute) the ten-second asking slows to thirty seconds and goes back when none comes, so a server that has the option off loses nothing. Messages of a kind the app does not know are ignored. Tests of the parsing, the address, the reconnection delays and the pace of the asking.
- **The readers of the contract are the ones the contract generates now:** the copy of `ArmorParsers.kt` follows the schemas of the shared contract (the ceiling of the followed object number of a vision event).
- **The spoken turn can go with the session of the person, with no voice token on the phone:** when no voice token was entered, the sound goes raw to `POST /api/v1/voice/mobile-turn` with the session. The server keeps that route closed (403 `mobile_voice_disabled`, told in words and in all languages) until an administrator turns on "Voice commands from the phone" in Studio, and never opens it to a viewer; the switch of the phone, the permission of the microphone and the confirmations of the spoken orders are unchanged. With a voice token the turn goes as before. Tests of the controller and of what goes on the wire.
- **The pictures of the app are taken by a test in an emulator:** the fields and the button of the sign-in carry test tags, `ScreenshotsTest` (an instrumented test, skipped without a server) signs in against a real server and goes through the sections of the bottom bar taking a picture of each with `screencap`, and the workflow `android-screenshots.yml` (by hand or on a branch `screenshots-run/<name>`, never on main) starts the emulator and a real server and keeps the pictures as an artifact; the first pictures are in `images/screenshots`.

## [0.8.0.7] - Shared contract readers and push token registration

- **A new push token is told to the server only when the phone can read its session, and this is tried:** the decision and the call of `PushRegistration` are apart from the phone, with host tests against a server on the loopback (a readable session registers the token in the language of the phone, no session or another server's session or a key locked behind the unlocking of the phone sends nothing, an address that cannot be read sends nothing).
- **The connections and the two reports read the shared contract first:** a client of the connection history, the summary of a day and the heat map go through the generated readers of the contract, after the members that a closed object of the contract does not name are left out (a newer server that adds a member no longer empties the screen, and a document that is really wrong still gets nothing); what the contract does not describe is read by the tolerant readers the app already had, as the iPhone app does. Tests run every valid case of the shared conformance cases with an unknown member added.
- **The copies of the shared contract follow:** the readers know the optional `stack_min_free` and `stack_min_task` of the node health report and the event of the vision service.

## [0.8.0.6] - A spoken turn from the phone, off by default: a switch in Settings (*Orden hablada al servidor*, in the eight languages) adds a second microphone button to the Assistant. It records one phrase (up to ten seconds of 16 kHz mono sound, after

- **A spoken turn from the phone, off by default:** a switch in Settings (*Orden hablada al servidor*, in the eight languages) adds a second microphone button to the Assistant. It records one phrase (up to ten seconds of 16 kHz mono sound, after the permission for the microphone is asked, the first time the button is tapped), sends it raw to `POST /api/v1/voice/turn` with the voice token (typed once and kept sealed in the Android Keystore) and drops it, and shows the number of the challenge mode of `voice.silence_confirmation` on the screen for nineteen seconds, as the wall panel does, without ever saying it. With the switch off the app never opens the microphone, never asks for the permission and never sends a sound; a refused permission, a missing token, a viewer, an answer that is not a voice reply and a number that is not two to six digits all end the turn without showing anything. The last fifty events are written to a short audit trail on the phone (no words, no sound). `docs/CLIENT_BOUNDARY.md` explains how this changes what the phone fails closed on. 25 JVM tests cover the switch, the permission, the token, the expiry and the malformed number.

- **The challenge mode of the voice silence option is covered:** the server can now ask the voice service for a number that is shown on the wall panel and never said aloud. A written command that silences the alarm still asks for the signed confirmation and never less (only the spoken turn above shows the number); tests keep that answer and the reader of the number of a spoken turn (two to six digits, absent otherwise).

- **A firmware image made for another board is refused in the words of the person, as in Studio:** the answer `wrong_board` of the server now has its own phrase (in the eight languages) next to `bad_proof` and the other codes of the security screens, instead of the general "it did not work"; a test covers it.

- **A test keeps the readers of the screens from drifting away from the shared contracts:** every valid node health message of the shared oracle goes through the strict generated reader and through the tolerant reader of the health screen, and the fields shown must be the ones the strict reader found; the messages the strict reader refuses must not make the screen fail. The generated readers follow the stricter public DNS information of the network contract.

- **Instrumented tests in an emulator:** `app/src/androidTest` holds the first instrumented test (the app installs and runs inside an API 34 emulator with its own identity) and the workflow `android-emulator.yml` runs it on a GitHub runner, by hand or on a branch named `emulator-run/...`, never on main, never on a phone. The tests of the screens against a simulated server are added to it one at a time.

- **Update the machine from the phone:** a new screen in More (administrators only) shows the programs the maintenance helper can update, checks what is installed against the newest release without changing anything, and applies the update of one program after its name is typed again, a new proof of identity when the phone is outside the house, the one-time code of the administrator and the lock of the phone. The plan of the check is good once and counts down on the screen, the job shows its steps, bar and log, every refusal of the server has its own words, and the screen offers nothing while the server or the helper has the switch off (the default). Only a signed release is ever put in place. Texts in the eight languages.
- **The readers of the shared messages are in the app:** `ArmorParsers.kt`, generated by ARMOR-COMMON from its schemas next to the data classes, checks a document against the schema (`checkMessage`, the same checks and the same ASCII meaning of the patterns as the other readers) and builds the data class (`parseTelemetry`, `parseAlarm`, ... or `parseMessage(name, object)`). A test runs the seeded cases of the contracts (each with the verdict of the Python validator) through them and keeps the copy equal to the one ARMOR-COMMON generates.

## [0.8.0.5] - The data classes of the shared contracts are in the app: the data classes and the one numbering of ports that the shared repository generates from its schemas are kept in the app, and a test fails when they differ from what... (and 1 more changes)

- **The data classes of the shared contracts are in the app:** the data classes and the one numbering of ports that the shared repository generates from its schemas are kept in the app, and a test fails when they differ from what the shared repository generates now or when a valid message of the shared vectors does not fit its class field for field.
- **The pairing code of a node, shown and scanned in the node set-up:** the Bluetooth node set-up shows a QR code with the name of the node and the address of the server (no password, token or certificate in it) and scans one with the Google code scanner; the node of a scanned code is marked in the list of nodes found, and the app says when the server of the code is not its own. Texts in the eight languages.

## [0.8.0.4] - A trusted phone, off by default: when the administrator turns on client.trusteddevices in Studio, a switch in Security (Bloqueo con el teléfono) lets this phone register a key pair made in the Android Keystore (ECDSA P-256,... (and 2 more changes)

- **A trusted phone, off by default:** when the administrator turns on `client.trusted_devices` in Studio, a switch in Security (Bloqueo con el teléfono) lets this phone register a key pair made in the Android Keystore (ECDSA P-256, never exported, usable only while the phone is unlocked) with the server. If the server ended the session, the app signs a one-time challenge and gets a new session for the hours the administrator chose, instead of sending the person to the password and the code; a phone the server no longer knows forgets its id and falls back to the ordinary sign-in, and turning the switch off or signing out ends the phone at the server. The server can end any phone from Studio. The eight languages are in. What a real phone must still show: the fingerprint tied to every renewal is not asked (the lock of the phone option already covers the app). Tests: 12 new.
- **The launchers find the shared repository through `ARMOR_COMMON_DIR`:** `build`, `build-test`, `test` and `run` (`.sh` and `.bat`) use the folder named by that variable when it is set and the sibling `ARMOR-COMMON` folder otherwise, so a checkout with another layout builds without changing a file.
- **The alarm code `alarm_siren_fault` (the siren of a panel may not sound) is told in the eight languages:** the copies of the shared table of alarm codes and of their help follow the originals.

## [0.8.0.3] - What the person sees follows the capabilities the server announces, a build that only talks HTTPS is available behind a switch and a diagnostic report can be shared with whoever helps

- **What the person sees follows the capabilities the server announces:** the session now carries what the signed-in person may do (arm, disarm, acknowledge, operate, camera control, administer) and the app shows, hides and disables from it instead of from the role alone: the arm and disarm buttons, confirming alarms, the camera controls and the administrator screens each follow their own action, and an order the server does not allow to the person is refused before it is asked, with a message in the eight languages. A server that sends no capabilities (an older one) keeps the behaviour by role. Tests: 422 (before 417).
- **A build that only talks HTTPS, behind a switch:** building with `-Parmor.cleartext=false` uses a network configuration that refuses plain HTTP everywhere (the system authorities and the ones installed on the phone still count); without the switch nothing changes and plain HTTP stays allowed for the home network until the HTTPS profile of the installation is proven there. A test checks both configurations and the wiring.
- **A diagnostic report to share with whoever helps:** the About dialog gains Share diagnostic, which hands the phone's sharing sheet a short report (app version, Android and device, language, server host, role, whether notifications are allowed, whether battery optimisation is off for the app, whether the alarm watcher is on and the last answers of the server by route shape and status). It holds no password, token, PIN, query or message text, nothing is sent by the app itself, and the answers are kept in memory only.

## [0.8.0.2] - Every answer of the server, the weather and the version check is read up to a limit and the MJPEG reader gives up on a stream that shows no picture

- **Every answer is read up to a limit:** the answers of the server (8 MiB of JSON, 16 MB for the picture of the heat map), of the weather service and of the release check are no longer read to their end whatever their length; one over the limit fails like a lost connection, and the start of an error answer (4 KiB) is all that is read to name the cause.
- **The MJPEG reader gives up on a stream that shows no picture:** looking for the start of a picture, or for the next segment of one, stops after the size of the biggest picture accepted instead of reading a stream without end.
- Tests: 412 (before 405).

## [0.8.0.1] - The detail of every alarm shows its help text and the Gradle cache speeds up the CI

- **The detail of every alarm shows its help text:** the shared table now has the help of all the alarm codes (what it means and what to check), in the language of the person; the tests read the real table.

## [0.8.0.0] - The summary of a day and the activity heat map for administrators and operators, the floor of each radar on the radar screen and the help of each alarm code with the false-alarm mark in the detail of an alarm

- **The summary of a day and the activity heat map, for administrators and operators:** More > Reports (not offered to a viewer or a wall panel's account) shows the summary of a day with its counts, patterns and text in the language of the app, and the heat map of a camera as a picture with its caption. Each report is off in the server until an administrator turns it on; what the server answers when it is off, not set up, busy, failing or asked too often is told in words that say what to do. Eight languages, Portuguese of Portugal included.
- **The radar screen says on which floor each radar is:** the floor that Studio stores for a radar (0 for the ground floor, only a whole number from 0 to 29 counts) is read from the design and written next to the name of the radar on the plan (the app only reads it). A design without it shows nothing new. The iPhone app has no radar screen yet, so it has nothing to show.
- **The help of each alarm code comes from the table every client shares, and the detail of an alarm shows it and the false-alarm mark:** `alarm_facts.json` (a copy of the one in ARMOR-COMMON, compared with it by a test) now holds, besides the labels of the facts, what each alarm code means and what to check, in the eight languages (Portuguese of Portugal included); the alarm card and the detail of an alarm show it, and the eleven texts that were written in the app are gone. An alarm that a person marked as a false alarm in Studio says so in its detail (the app only reads the mark).

## [0.7.9] - Arming modes of the server with their panel sync, the check before arming in a mode, a detail screen of an alarm with its facts labelled in the eight languages and a lighter background watch

- **The detail of an alarm:** touching an alarm in the list (active or closed) opens its detail with the severity, the source, the time, the state and every fact the alarm carries (the device, the port, the panels that did not confirm the arming mode and what each answered...) with its label in the language of the app. The labels are the table of the contract (`alarm_facts.json`, a copy of the one in ARMOR-COMMON kept equal by a test); a fact the table does not know is shown with its key as it comes, so no alarm and no fact is hidden. The two new buttons are labelled for screen readers.
- **An alarm panel that does not confirm the arming mode is told in the alarm list:** the alarm `mode_panel_sync_failed` reads in the language of the app from the shared table of alarm sentences (the copy in the assets is the one of the contract).
- **The home screen shows what the alarm panels did about the arming mode:** when the server asks the panels to arm with the profile of the mode (`panel_sync`), the app reads it and says waiting, confirmed, or not confirmed (listing the panels that refused, did not answer or could not be asked); it shows nothing against a server that does not send it, and never shows a panel as confirmed before the server does. The texts are in the eight languages.
- **Arming in a mode runs the check before arming:** when the system is disarmed and a mode is chosen in the picker (Away, Home or Night), the app first asks the server what would leave the perimeter blind or noisy and shows it, as the plain arm and the console do; with nothing found, or no answer, the server decides as before. A switch between modes of an armed system is not an arm and is not checked.
- **Arming modes of the server (Away, Home, Night):** while the server has the arming modes on, the arm button of the status screen opens a picker to arm in a mode, switch between modes or disarm. A mode with nothing assigned asks to be confirmed (the server refuses it otherwise), a change to a mode that defends less than the one in force asks for the PIN like a disarm, and the status says which mode is in force. With the modes off, or against an older server, the app arms and disarms exactly as before. The phrases are in the eight languages. The picker does not run the check before arming that a plain arm shows.
- **The lights of Project status follow the evidence of the manifest:** the manifest says how far the repository has been shown to work (`evidence`: `host-test`, `simulator`, `bench` or `field`) and the validator fails when a light is above what that evidence and the maturity allow (`tools/status_lights.py`), so a green that never ran on real hardware cannot come back.
- **The background watch asks the server less often while the push alerts work:** with push available, the token taken by the server and no event found by the watch that the push failed to bring in the last six hours, the watch looks at the server every 120 seconds instead of every 10; Settings > Watch with push alerts chooses 10 (the usual pace), 60, 120, 300 or 600 seconds. An event more than 90 seconds old that only the watch announces brings back the fast pace for six hours. The text is in the eight languages.
- **The documentation covers the choice of notices, the sounds and voice, the banner and the watch pace:** the README (eight languages) describes the notice settings, a sound for each severity and kind, the voice of the alarms, the banner that opens the right screen, the language sent with the push registration, the two-lens camera windows and the slower background watch while push alerts work; the structure counts 367 tests and 1381 phrases.

## [0.7.8] - Notice settings, sounds and voice of the alarms, a window for each lens and the language of the phone in a push

- **A new Firebase token reaches the server at once:** when Firebase rotates the token of the phone, the app tells the server right away from the background, using the session it keeps (if the phone is locked behind the unlock-bound key, or the server does not answer, the token waits for the next start of the app as before). Until now the server went on pushing to a token that no longer existed until the app was opened.
- **The phone says its language when it registers for push:** the server then tells the notice of an alarm in the language of the app (one of the eight); the documentation of the push says so in the eight languages.
- **The sound and the voice of the alarms are chosen inside the app:** a sound for each severity and, above it, one for each kind of notice (radar alerts, cameras, nodes, devices, solar, electrical, network, alarm panels), taken from the sounds of the phone or from a file of the person's own (under 3 MB, kept in the notification sounds of the phone), each with a play button to hear it; and the voice that says the alarms (woman, man or any, child, adult or senior, plain, action hero or dark lord, the speed, and whether the low-severity notices are said too) with a button to test it. Everything is in the eight languages and covered by unit tests.
- **The README follows the universal layout:** security (with the permissions), interfaces, configuration, testing, troubleshooting and roadmap sections and the architecture and repository-structure pictures, in the eight languages; the test count is 342.
- **The banner of an alarm takes the person to the screen that handles it:** what a camera raised opens the cameras, a device's the devices, solar equipment's the inverters or the batteries, an electrical node's the electrical screen, the network's the network and an alarm panel's the panels, as Studio does.
- **Which notices the phone shows is chosen in the settings:** silence all of them, show them without sound or vibration (and without saying them aloud), and switch off by severity (high, low) or by kind (radar alerts, cameras that do not answer, nodes offline or silent, and the alarms of devices, solar, electrical, network and the alarm panels). A critical alarm always notifies unless every notice is silenced. The server's own push messages that the system shows by itself can only be filtered when the server sends them as data.
- **A camera with two lenses in one stream is two windows of the camera list:** each shows its half of the picture with its lens named, and the buttons act on the real camera.
- **The layout of the README is checked in the CI:** the validator runs the shared `tools/universal_readme_check.py` and lists, as a warning, what differs from the universal layout of the README.
- **The Overview of the README keeps its bullets apart:** two bullets that ran together are separate again, in the eight languages.
- **The pictures of the README come from shared tools:** `tools/make_architecture.py` draws `images/architecture.svg` from `docs/architecture.json` and `tools/make_structure.py` draws the Repository Structure (the text tree and the animated picture) from `docs/structure.json`; both measure every text, and `--check` fails when a picture, its description or the code it points to disagree. They are vendored from ARMOR-COMMON like the shared CI checks.

## [0.7.7] - The movement buttons follow what the camera can do

- **The movement buttons follow what the camera can do:** a camera that Studio says is fixed shows no movement button, one that only zooms shows only the zoom, and one that never said keeps every button.

## [0.7.6] - Every kind of node in the status screen, and the nodes screen with icons, search and forget

- **The status screen counts every kind of node, not only the radar ones:** "Nodes online" counts the radar, solar, electrical, alarm and wall-panel nodes together (the radar stream and the health every node reports, a node that is in both counted once), a new "Nodes by kind" line gives the figure of each kind, and the nodes that are not radar ones are listed under "Other nodes".
- **The nodes screen (Set up nodes) has buttons with icons:** a bin next to every saved node address removes it, "Open" and "Set up" are icon buttons, and a search button asks the network node to look again, with a progress ring while it searches.
- **A node the server still lists although it was taken away can be forgotten:** a bin next to each node in "Through the server" asks for confirmation and removes the node and its health warnings (an administrator only; a node the server no longer knows is not a failure).
- The new texts are in the eight languages.

## [0.7.5] - One table of alarm codes for every client and the quality of the camera picture is asked for explicitly

- **One table of alarm codes for every client:** the sentence of each alarm code (58 of them, in the eight languages, including the one about a public name that no longer points home) is read from a copy of the table that the server and Studio share, kept equal by a test; the phrases of the app are used only for a code the table lacks.
- **The quality of the camera picture is asked for explicitly:** a tile of the grid asks the server for the lighter picture from outside the house and the normal one at home, the full view lets the server decide.

- **Two addresses, at home and away:** the sign-in takes the address of the house and, optionally, the one for away from home (a name that follows the house, or the VPN). The phone's network says where it is (Wi-Fi or cable: home; mobile data or a VPN: away) and the address for that place is used; if it does not answer, the other is tried, and after a few silent passes the app looks again. The session is carried over to the other address (it is the server's, not the address's), the top bar says "At home" or "Away from home", and the message says exactly what failed (no network, the house cannot be reached from outside, neither address answers, the certificate changed).
- **Trust in the certificate:** the key of the installation's certificate authority (or of the server's own certificate) is remembered the first time the app connects over https, or paired by pasting the text of the QR code of Studio (More > Settings > Server certificate); a different key is refused and the person is told, several keys can be kept for a renewal, and a private authority nobody paired is refused. Once a server has been reached over https, plain http to the same host is refused.
- **Push with data only, announced once:** a push message that carries the id of the event (`event_id`, `type`, the subject, `severity`, `code`, `armed`) is turned into the notice in the language of the phone; the ids already announced are kept per server, so an event that arrives by push and again by the watch (in either order) is announced once, and a notification the system showed by itself is only noted. The contract is in docs/PUSH_NOTIFICATIONS.md. It needs the Firebase project of the installation and a server that sends data messages; it has not been tried on a phone.
- **The open app and the watch share one reading of the server:** one client for the process with a short memory of the status and the history (an order makes it stale), and the watch leaves its turn to the app while the app is reading, so the requests to `/api/v1/status` do not double.
- **The panel of a node through the server** (More > Configure nodes > Through the server): the server relays the node's own page to the session the app has, so a node can be configured from outside the house; the session cookie is put in the WebView for that server only.
- **Saving the settings of a node from its panel no longer uses an object added to the page:** the file arrives through a message port made for that download and handed to the node's own origin, and is checked (name, size, base64) before it is written to Downloads.
- **Cameras:** a dropped stream is asked for again after 1, 2, 4... seconds (30 at most) instead of staying dead, the stream stops while the app is out of sight, and two bitmaps are decoded in turn instead of a new one per picture; away from home the pictures are decoded smaller.
- **R8 and lint:** the release is shrunk and obfuscated, and a lint warning stops the build; what is deliberate (plain http for the house, user certificates for the installation's authority, the pin on top of the system's trust manager) is written down in `app/lint.xml` with its reason.
- **Real bugs found by lint:** the lock of the phone needed the biometric permission, which was missing; encoding a path piece and reading a picture used two methods that exist only from Android 13, so a phone with Android 8 to 12 would have failed there; the node-writing call compared with the wrong constant; the launcher icon has a monochrome version.
- **Eight languages** for every new text; 319 unit tests.

## [0.7.4] - The lock of the phone, the alarm window of the open app and tests against the answers of a real server

- The repository has a security policy, a code of conduct, a contributing guide and a support file.
- The banner follows the animated style of the ecosystem banners, with the name, the kind and the technologies of the project.
- **The lock of the phone protects the app:** Security > "Lock with the phone" asks for the fingerprint, the face or the PIN, pattern or password of the phone itself before arming, disarming, silencing a siren, unlocking a lock, a circuit or a critical device, ordering the nodes, operating a battery and deleting a recording. It is on by default only when the phone has a fingerprint or a face; a phone with only a PIN falls back to it when the person turns the switch on, and a phone with no screen lock is never asked for anything (the page says why). One check counts for 0 seconds (every time), 30 seconds (the default), 2 or 5 minutes.
- **Optionally, behind the lock to open the app (off by default):** the app shows a locked screen until the phone recognises the person, and locks again after the time away that the person chose. The locked screen always offers the way out, "I cannot: sign in with the password", which forgets the session and the remembered sign-in kept on the phone; nobody is shut out. The session kept between launches is only tried once the person has got in. Turning a switch on first proves that the phone can answer, and turning one off asks again.
- **The server can raise it, never lower it:** the new security option `client.device_lock` (Studio, Configuration > Security: "the person decides" by default, "also for the sensitive actions", "also to open the app") reaches the app with the session; the app keeps the last value so it also holds before the next sign-in, shows the switch as required by the administrator and never goes below what the person chose.
- **Optionally, the key of the saved session is tied to unlocking the phone (off by default):** Security > "Lock with the phone" has a switch that makes the Keystore key sealing the session and the remembered sign-in one that Android lets be used only while the phone is unlocked. It comes with a visible warning: after a restart of the phone, or if Android closes the app, the alarm watch in the background waits until you unlock the phone and no alert comes in between. What is kept is left alone while the phone is locked (it is not taken for unreadable and dropped), turning the switch moves it to the other key, and turning it on is asked with the lock of the phone. The server does not control it, because it would cut the alarms of every phone without asking. Not run on a phone yet.
- **Eight languages** for every text of the lock and its settings.
- **An alarm window in the open app:** while an alarm waits for a person, a banner over every screen but the alarms pulses (red and fast for a critical one, amber for the rest, still when the phone has its animations off), says which alarm is the worst and how many wait, and lets the app be used under it. It has View alarms, Confirm (not for a read-only user) and Close; a closed banner comes back when another alarm arrives. The alarm of a duress PIN is never shown.
- **The app is tested against what a real server answers:** the status, the alarms, the history, the cameras, the recordings and the solar overview captured from a server fed by the simulator are test fixtures, and tests read them through the real client; the tool that captures them is in the repository.
- **Node control (More menu, administrators only):** restart, pause, resume, standby ("work off, still connected"), identify, diagnostics and maintenance on or off for one node or for all of them, the same eight operations as Studio. Nothing in it erases settings or credentials, resets a node to the factory or puts it to deep sleep.
- **Typed confirmation:** a restart, a pause and a standby ask for the node's name typed again, or for the word RESTART, PAUSE or STANDBY when they go to all nodes; the new proof of identity the server asks for is asked by the same dialog as for the other critical actions, and the order then goes by itself.
- **Warnings before the order:** a restart leaves a node out of service for about a minute (all at once is not recommended; the rolling mode puts the alarm panel last), a pause ends by itself, a standby does not (it stays across a restart and is ended with Resume) and is never described as a power-off, maintenance only stops the "node is silent" alerts, and an alarm panel or a radar paused or on standby leaves the house NOT protected.
- **Progress of each node:** the order under way is followed every two seconds (sent, acknowledged, offline, back, applied, refused, no answer) with the state the node is left in, the time it has left, the diagnostics it gave and the reason when it refuses (an update, an upload, a slot copy or a battery operation under way, a repeated restart); the latest orders are listed.
- **The node list shows** whether a node is paused, on standby or in maintenance, from its health report.
- **Eight languages** for every text of the screen and its refusals.

## [0.7.3] - Battery maintenance for administrators

- **Battery maintenance (More menu, administrators only):** the simple operations on a Pylontech battery through its gateway node - set the clock, clear the statistics counters or the log, restart or shut the battery down, write the total capacity the maker gives for the model, switch the MOSFET-failure test on, clear a fuse fault and switch an output (charge or discharge MOSFET, buzzer, heater) on or off. The limits, the protections, the serial number, the memory, the firmware and the expert console stay in Studio.
- **The same two steps as Studio:** the server has the node read the battery and check everything; the screen shows exactly what will be done, the battery's model, serial number and firmware and the risk (and that an operation cannot be stopped once it starts); only then "Do it now" writes, with the battery's serial number typed again, and the new proof of identity the server asks for is asked by the same dialog as for the other critical actions.
- **Progress and result:** a bar and the step while it runs, then the outcome in plain words (it worked and was read back, the read-back does not match, it stopped midway, the battery did not answer, the node refused), what changed, and the history of the latest operations.
- **Refusals in words:** the wrong serial number, a battery that is working or has an active protection, a write a moment ago, too many wrong attempts, a node with writing off, no service password in the node and every other answer of the server and of the node are explained in the eight languages.

## [0.7.2] - The details of a battery module, its event log and what a battery alert means

- **Each battery module shows** its model and the versions of its board and software, its cells, the current it allows each way, the speed of its console and the state of health of its cells (the abnormal one marked).
- **The event log of the battery, read-only,** newest first, with the protection fields exactly as the console prints them.
- **Warnings about the models a group mixes** (the master is the newest model, only C, UP and US5000 models from the 9th module on, a 24 V model apart), from the makers' manuals.
- **What a battery alert means and what to check,** two lines under the alert, in the eight languages; two new alerts (an abnormal cell and an overcurrent) with their texts.

## [0.7.1] - The server link is an interface and refusals carry their code

- The app's link to the server is now an interface (`ArmorApi`); the HTTP client is one implementation of it, and the view model and the alarm notifier depend on the interface, so a test can stand in for the server.
- A refusal from the server carries its status, its short code and its words as one value (`ApiError`), read once, instead of every screen digging the code out of the message text.
- Batteries in the Solar tab show, when the cells are shown, the lowest and highest cell of each module for the day with the cell number and the time, and the widest gap of the whole bank today; they come from the server and are written in the eight languages.
- The Solar tab shows, with the cells of a module, the protection counters of its console that are above zero (named as the console prints them, with a note that their meaning is not official), and the new alarm for a protection counter that went up is worded in the eight languages.
- The alarm for a battery over the voltage at which its own protection acts is worded in the eight languages.

## [0.7.0] - A switch for the update check at start

- The update check at start is now a switch in More > Updates, off by default: nothing asks GitHub on its own unless it is turned on, and a note says that the weather and the radar use external weather services. The button "Check for updates" still works at any time. In the eight languages.

## [0.6.9] - Updates are checked against the installed key, and smaller safeguards

- A downloaded update is compared with the installed app before Android's installer is opened: if it is signed with another key the app says so in plain words and drops the file, instead of leading the person through the permission screens to a refusal. A key that was rotated from the installed one still matches, and when either side cannot be read Android decides, as before.
- A role the app does not know only looks: besides the viewer and the wall-panel roles, any other role the server might name later gets no arm, disarm or camera buttons (the server refuses what is not allowed anyway). An empty role, not told yet, is unchanged.
- After too many wrong PINs the message says how long to wait ("try again in 45 s", "in 3 min") when the server tells it, and keeps the old sentence when it does not.
- The sign-in notes when the server address is a public IP address: it works until the provider changes it, so the app suggests a name that follows the house (dynamic DNS). A name or an address of the house shows nothing.
- Nothing of the app is taken in a backup or a transfer to another phone, also by the rules Android 12 and later read (the saved address, the sealed sign-in and the push token stay on the phone).
- A test reads every text of the screens and fails when one has words of its own outside the translation, so a new text cannot stay in Spanish in the other languages; a file that only held an unused helper was removed.
- The new phrases are in the eight languages, and the tests cover the comparison of keys, the roles, the wait, the address and the translation of the texts.

## [0.6.8] - Restored sessions

- **A kept session now really is accepted after the app is reopened:** the cookie put back from the vault was sent in the old versioned form (`$Version="1"; name="value"`), and the server read its value with the quotes and never found the session, so the sign-in was asked for again. It is now sent as a plain `name=value` cookie.
- More tests: the HTTP client against a real local server (headers, refusals, redirects, encoded paths, tickets, sign-in steps, PIN and panel commands), the state of the screens (roles that only look, sign-in, second factor, proof for critical actions, sign-out) and every parser against answers of the wrong shape.

## [0.6.7] - Connections in the history

- The History screen has a second, read-only list: the devices and apps that connect to the server (Studio, this app, the panels of the nodes, the voice service), when each was last seen, its open sessions and its sign-ins and refusals, refreshed while it is open. The address is shown only when the signed-in user is an administrator.
- The app says what it is and which version in every call to the server (`X-Armor-Client`), so it appears in the history of connections as itself.
- The new phrases are in the eight languages, and a test reads the list tolerantly (unknown kinds and malformed entries are left out).

## [0.6.6] - Remember me on the sign-in

- The sign-in has an optional **Remember me** box (off by default): the user and the password are sealed with a Keystore key of their own, for that server only, and filled in again when the session has ended.
- Unticking the box forgets the saved user and password at once, and they are only kept after the server accepted the sign-in.
- The note under the sign-in says which of the two is true (password not kept, or kept encrypted), in the eight languages.
- Tests cover the vault: the right server, a different key, line breaks, nothing readable on disk, and clearing.

## [0.6.5] - Node health and arming modes

- A Node health screen in More: for every node its kind, firmware, uptime, why it last restarted (a crash is marked as unexpected), free memory, link and Wi-Fi signal in words, broker connections, restarts of the last day, tasks short of stack, the last error and the warnings the server raised; the nodes that need a look come first, and the nodes that sent no report are named.
- The Alarm panels screen offers a mode picker (Away, Home, Night and the owner's own, with a summary of the chosen one) and a button that arms in it, for a panel whose firmware says it understands the modes; an older panel keeps the two buttons and says why. The card and the recent orders name the mode.
- Eight languages for every new phrase, and unit tests for the readings and the wording.

## [0.6.4] - Silence the siren of a panel from the phone

- The alarm panel screen shows a Silence siren button while a siren sounds (administrators, when the server allows commands); it asks for the PIN, which the server checks and never sends to the node, and the system stays armed.
- The event list names the new event siren silenced with the PIN; phrases in the seven translation tables; model tests cover the new wording.

## [0.6.3] - A zone in trouble is shown, and the app is signed with its own release key

- A zone that the alarm node cannot read is shown as cannot be read (in the amber of a warning) in the alarm panels, and the warning that the server raises for it has its text in the eight languages.
- The app is signed with the owner's own release key, kept outside the repository, instead of the key of a development computer. Android treats it as a different publisher: the first update from an older version asks to uninstall the app and install this one once; after that, updates install over it.

## [0.6.2] - Signing in from outside the house is explained, and the status screen shows the whole system

- **Signing in from outside the house:** typing a public address (or a name) without https:// used to leave the Enter button disabled with no explanation. The sign-in now says why, offers a one-tap "Use https", and a guide (VPN or public address with https) explains every step, in the eight languages.
- **The status screen shows more:** the alarm panels (how many, armed, sounding, without signal), the services of the system (running and failed), the cameras that are recording, and the security and remote access (second factor, VPN, sessions from outside); each card opens its screen.
- The status screen refreshes the new cards every ten seconds while it is open.

## [0.6.1] - The Security screen scrolls

- The Security screen (second factor, open sessions, remote access) now scrolls, so every card below the first can be reached on a phone screen.

## [0.6.0] - Security: second factor, open sessions and the VPN and the dynamic DNS name from the phone

- **Two-step sign-in:** when the account has the second factor on, the sign-in asks for the six-digit code of the authenticator app (or a recovery code) as a second step, and says why when the server asks for it from outside the house and it has not been set up.
- **A Security screen in More:** set up the second factor with your password (the key and a link that opens the app), confirm it with the first code, keep the ten recovery codes shown once, and turn it off; see the sessions that are open (the house or outside, address, last use) and end one or all the others; and a button that shows how the server sees this phone.
- **A new proof for critical actions from outside:** a refused critical action opens a dialog for the password (or a code), and the action is tried again by itself.
- **The VPN, for an administrator:** set it up (the name or address the phone will use, the port, the network of the house), add a device and copy its configuration (it holds a private key, so it is shown with a warning), show it again or remove the device; the card says which UDP port to forward on the router.
- **A name that follows the house:** DuckDNS, Cloudflare or any address to call; the token is typed once and never shown again, and the card shows what is kept up to date and the last address told, with buttons to update it now or stop it.
- **The panels of the nodes through the server** are registered and trusted from Studio; the card says so and where.
- **The delete button of the library** is no longer offered to a viewer or a wall panel (the server refused it anyway).
- **95 new phrases in the seven tables**, checked by the test that every phrase of the source is in every table.
- **Tests:** 130 (before 125): the sessions, the second factor, the view from outside, the VPN and the DNS state are read as sent, the codes of the errors have their own phrases, and every phrase is in every language.

## [0.5.9] - The real error of an action reaches the person, a duress alarm stays silent and every role sees what it may

- **The error of an action is told as it is.** A wrong PIN, a locked PIN, a wrong password, a refused order and the rest were all shown as *the server could not do it*: the message of the error was lost to a name clash in the code. They show now, which also stops a person from trying a locked PIN again and again.
- **The alarm of a duress PIN is silent on the phone:** it is not notified, spoken, listed in the alarms or the history, or counted (the server tells the people who must know in silence; a phone that sounded in front of whoever forced the person to disarm would defeat it).
- **Cameras for every role:** a viewer could not watch any camera (the server asks for a stream ticket from that role); the app now asks for one, for everyone, and falls back to the plain address with a server that has none. The *views* picker is now how many cameras a page shows, with arrows for the rest: before, the cameras after the first few were not shown at all.
- **Roles:** only an administrator is offered the arming of the alarm panels (the server refuses anybody else), a viewer or wall-panel user no longer has the photo and recording buttons, and the dialog for disarming a panel says to type your PIN (it said there was none).
- **Notifications:** the channels an older server names for its push messages exist here too, with the sound of an alarm, so that a critical alarm that arrives with the app closed still sounds; signing out drops the phone's Firebase token, so a phone that could not tell the server (a viewer, a server that is down) stops receiving alarms.
- **Changing the server in Settings signs the person out of the previous one** (before, the next refresh failed with *the session expired*).
- The spoken alarms use the language of the app and try again when the voice engine failed once; the stop of a held camera key goes out even when the screen closed with the finger down; the search for missed alarms stops at an empty page.
- Texts that were not translated now are: the errors of the video, *N people*, *N units*, *fault*, *seen by ... still active*, the kind *interior* and the geocoding language of the weather; a node that is an alarm panel or a touch panel is named as such in the node set-up.
- Robustness: a media item or a camera with a missing field no longer fails the whole list, a failed connection is closed, and the tables of texts and the key of the session are safe to use from the service and the screen at once. The page of the weather radar no longer interprets a place name as HTML.
- **HTTPS with the installation's own authority:** the app trusts the certificate authorities the person installed on the phone as well as the system's (a network security configuration), so the TLS profile of ARMOR-DEVOPS, whose authority is made locally, can be used; plain HTTP is still limited by the app to a private address.
- The documents say what the app does today: the sign-in with a Studio user and its roles, the stream tickets, the duress alarm, the Bluetooth pairing with its PIN and the five kinds of node, and that the APK is signed with the maintainer's Android debug certificate until a release key is made (the README no longer says otherwise).
- Tests: 125 unit tests; new ones cover the silent duress alarm (event and alarm parsers, the notices), the end of the search for missed events and the kinds of node.

## [0.5.8] - Push alarms through the installation's own Firebase project

**Push when the app is closed:** the phone registers its Firebase token with the server once signed in and takes it back at sign-out; the server's alarms then reach it as notifications on the channel of their severity (critical ones sound like an alarm), whether or not the app is open.
It is the installation's own: the build reads `app/google-services.json` (never kept in the repository) and, without that file, has no push at all and works as before. The steps to get the file are in docs/PUSH_NOTIFICATIONS.md.
A new server route lets a phone take its token back with a POST, for HTTP stacks that send no body with DELETE.

## [0.5.7] - Portuguese for the voice assistant

- The voice assistant of the server is now told the language of the app also in Portuguese, so a phone set to Portuguese gets its answers in Portuguese instead of English.

## [0.5.6] - Public address in Network and a read-only role

- The Network screen shows the public IP address of the house, the provider and the place (with the country in the language of the app), as the network node reports it.
- A user with the viewer role now only looks: the app reads the role of the session, the arm and disarm button, the acknowledge buttons, the switches of the devices, the commands of the alarm panels, voice orders, the camera pad, deleting recordings and the network sweep are refused or off, with a clear message.
- A server that does not say the role leaves all the buttons, and the server still refuses what is not allowed.
- Tests cover the read-only role and the parsing of the public address.

## [0.5.5] - The app in eight languages

- The whole app is now in English, Spanish, German, French, Italian, Japanese, Chinese and Portuguese: every screen, button, message, notification and error, about 830 phrases in seven translation tables.
- A language picker in More > Settings; without a choice the app follows the phone's language when it is one of the eight, and English otherwise. The change shows at once, with no restart.
- The alarm notifications and the spoken alarm use the language of the app, and the voice commands are heard and answered in it (the server's voice assistant is told English when the language is Portuguese, which it does not know yet).
- The weather shows its days and months in the language of the app, written by the phone's own calendar.
- The Bluetooth set-up of a node now tells you to type the PIN that the node shows on its USB console when Android asks to pair.
- Tests keep it complete: every phrase of the source has its text in all seven tables, a translation keeps the holes of the original, the tables have the same phrases and the language choice falls back to English.

## [0.5.4] - Check before arming, sounds by severity and spoken alarms

- Arming now runs the server's check first and lists what would leave the perimeter blind or noisy: a silent radar node, an open zone, a camera that does not answer, an open door or window.
- When something blocks, the dialog says so and the button reads "Arm anyway", so arming stays possible but never by accident.
- Critical alarms and warnings now use separate notification channels, so you can silence the quiet ones without losing the loud ones.
- Alarms can be spoken aloud when they arrive, with the text of the alarm.
- A new Sounds and voice panel in More chooses which severities make a sound and whether alarms are spoken.

## [0.5.3] - Sturdier parsing, per-origin alarm tracking, a media viewer and a watcher that survives a reboot

- A field the server sends as null no longer shows as the word "null": every model reads text through one helper.
- An alarm is tracked per origin and expires after a limit, so a repeated condition wakes the phone again and an old alarm does not.
- Events are merged and de-duplicated, and a history request asks only for what is newer.
- Photos and recordings open in a viewer inside the app, and deleting one asks first.
- The live picture reads the structure of each JPEG instead of guessing its end, and decodes at a smaller size when the screen is small.
- The Bluetooth set-up honours the back button, limits the networks it scans and checks the job before it reports success.
- The address of a node accepts only four plain octets, and the panel of a node is opened with a token bridge that is closed with the screen.
- The background watch starts again after the phone reboots, as a foreground service of a declared type.
- Signing out forgets the session, and the login cookie is saved only when it changed.
- The update check downloads once, follows only https redirects and shows a single progress.
- Settings are edited as a draft and saved together, and the state updates are atomic so two refreshes cannot lose each other's changes.

## [0.5.2] - Roller shutters, gate and garage door motors and water heaters

- **Devices:** the new kinds of the server - motorised roller shutter, gate motor, garage door motor and water heater - with their names, icons and cards; the motors and the shutter have the open and close buttons (the water heater, the switch).
- Tests for the labels of the new kinds and the words of their commands.

## [0.5.1] - A sounding central wakes the phone, and the PIN to disarm

- **An alarm of an ARMOR-NODE-ALARM node** (sounding, a zone in tamper, locked out, gone quiet) is told like the other alarms, armed or not, and its source is named by node and zone. Before, `source_type` `alarm` was not on the list and the phone stayed silent. The app has not been compiled with this change: only the unit test was written.
- **Disarming asks for the PIN** (the system, and an alarm panel) in a dialog with a numeric field; a wrong, locked or missing PIN is told in words. The alarm of a disarm under duress has its sentence. The app has not been compiled with this change.

## [0.5.0] - The alarm panels, and the electrical devices of the house

- **More > Alarm panels:** the ARMOR-NODE-ALARM nodes. One card per panel with its phase and mode (disarmed, leaving, armed, entry delay, ALARM; away or at home), the siren, its zones (kind and closed, open, tamper or left out) and its last events told as how long ago; the node finder is there too. The screen reads the panels every three seconds while it is open.
- **Arm and disarm from the card**, only when the server (`ARMOR_ALARM_COMMANDS=1`), the node and the broker all allow it (the screen says so when the server does not). A disarm carries no PIN, so the app asks first; a command the server refuses is explained in Spanish, and what the node answered (accepted, a zone is open, it did not answer) shows on the card. An accepted command is not an armed alarm: the card follows what the node says next.
- **The alarms of a panel** have their own sentences: it is sounding, a zone shows tamper, the panel is locked out after wrong PINs, the node stopped answering.
- **Devices:** the circuit-breaker and energy-meter kinds with their voltage, current and energy, and a command to a device that matters (a circuit of the board, a critical one) asks first and goes with the confirmation the server wants.
- **Alarms:** the solar alarms (cells unbalanced, battery hot, cold or worn, inverter hot) and a watched device that came back onto the network are named in Spanish.
- **Tests:** the parser and the wording of the panels, the summary line, and every new alarm code having a sentence of its own.

## [0.4.9] - The configurator of the nodes inside the app, and more commands

- **More > Configure nodes:** the configuration panel of a node (radar, solar, electrical) inside the app - its own page, with every menu and parameter, the login, the firmware update and the import and export of the settings - as if it were opened in a browser. Choose one of the nodes the network node found, or type its address (only an address of the local network is opened). The page can ask for a file (the settings to import, a firmware) and the phone's file picker answers; the exported settings are saved in Downloads; and the panel only goes where the node is. Back goes back through the pages of the panel and then out.
- **Assistant:** fifteen commands instead of four, with fifteen phrases to tap - the alarms, the nodes, the cameras, who the radars see, the solar system, the consumption, the network, the time, help, and lights on and off - next to arm, disarm, the state and silence.
- The alarm of a camera that saw movement (the observation service) is named in Spanish.

## [0.4.8] - The Assistant: written and spoken commands

- **More > Assistant:** send commands to the system as text or by voice. Type one, tap one of the four suggestions (*System state*, *Arm the system*, *Disarm the system*, *Silence the alarm*) or press the microphone: the phone's own speech recognition (the system's dialog, so the app asks for no microphone permission) turns what you say into text and it goes the same way. The server asks the voice gateway what it means and carries out what is accepted with your session. Arming and disarming ask for a second turn, shown as *Confirm* and *Cancel* under the question. The answer is also said aloud by the phone's voice (a switch turns it off) and the conversation can be cleared. It says so when the system has no voice gateway installed.

## [0.4.7] - The weather map without its diagnostic line

- The plain-text line under the weather map (state of the page, errors, WebView version), which found why the map had no height, is gone now that the map works; the map keeps the height the app gives it.


## [0.4.6] - The weather map had no height

- **Real bug, found with the diagnostics of 0.4.4:** the page reported `map size 356x0`: the WebView gave the page a viewport of no height (width was right), and a map that takes all the height of nothing is a map of nothing, so only the buttons showed over a black box. The app now tells the page the height of its box (`?h=`) and the page gives the map that height outright, whatever its viewport says.

## [0.4.5] - The alarm watcher backs off when the server is down, and the version is checked

- **Alarm watcher:** while the server does not answer, the interval between attempts doubles (10 s, 20, 40, up to a minute) with a little jitter instead of staying at 10 s, and the notice says how long it has really been unreachable.
- **Version check:** the build stops when `versionName` and the project's manifest (`armor.project.json`) differ, so a release can no longer carry a number the manifest does not say.


## [0.4.4] - The weather map says what it is doing, and the video no longer grows a list of bytes

- **Weather radar:** under the map, in plain text that stays readable even when the page paints nothing, the app shows the state of the page (loading, loaded, percentage), the errors of its JavaScript, the failed requests and the version of the phone's WebView, so a map that does not appear says why. The map now fills its box with fixed positioning and measures its size again when the WebView gives the final one (it could be measured when it was still empty and then never draw), and a failure of the page's script is reported before anything else runs.
- **Camera video:** a picture of the stream is read into a byte buffer with a limit (8 MB) instead of a list of single bytes, which was slow and used far more memory per picture.

## [0.4.3] - The weather map no longer comes out black on phones that paint it badly

- **Weather radar:** on some phones the WebView paints the 3D-transformed pictures of Leaflet as black squares, so the whole map was black. The map now uses plain 2D transforms and no animations, the WebView has the page's own colour behind it (a page that does not paint is told apart from a dark map), and the bottom of the map says how many pictures of the base map arrived and how many failed, so a map that stays dark says why.

## [0.4.2] - The weather radar loads again, the session is remembered and the site radar fits the screen

- **Weather radar:** the radar page is now served from a private https address that the app answers from its own assets, instead of being opened as a file (recent Android versions refuse the file permissions it relied on). If it still cannot load, the screen says so and offers *Reintentar* instead of showing an empty box. A map inside the list pans with the finger instead of scrolling the list.
- **Signed in between launches:** the app keeps the server's session cookie, sealed with a key held in the Android Keystore, and opens already signed in (also for the alarm watcher service). The password is never stored. A session the server has ended, or a changed password, is refused and simply asks for the login again; signing out forgets it.
- **Radar tab:** the 2D and 3D views now fit the real content (ground, buildings and the field of every radar) and are centred on it, instead of fitting a box that included the empty space around the origin, which left the site small, far away and off-centre.

## [0.4.1] - The radar map still showed nothing on a phone that could not reach the CDN

- **Real bug, reported by the user:** 0.4.0 had already fixed the WebView's cross-origin block, but the radar still showed nothing on their phone - not even the base map, which needs no special permission at all. The actual cause: Leaflet itself (the map library) was loaded from `cdnjs.cloudflare.com` at runtime; Studio never has this problem because it gets Leaflet from its own build (an npm import), not a CDN. Leaflet is now bundled in the app (`assets/leaflet/`), so the map never depends on reaching that CDN.

## [0.4.0] - Weather with its live radar, Services, node finding and the switches of the electrical nodes

- **Weather** (More menu): the weather of the place you choose - by name - because guessing it from the network would be wrong. Shows the conditions now, the rain of the next hour, warnings the forecast implies, the next 24 hours, ten days, the air quality and pollen, the sun and the moon, and a live radar of rain (last two hours, animated) and of clouds (Meteosat infrared) over a map. Nothing is asked of the Internet until a place is chosen, and only its coordinates leave the phone; it never goes through ARMOR-SERVER.
- **Services** (More menu): every program of the system and every field node, running or not, grouped by family (Core, Network, AI and voice, Field nodes), with its state, systemd unit details, PID, port, memory, restarts and how long it has been up. Read only. Needs ARMOR-SERVER 0.3.9 or later.
- **Find nodes on the network** (Solar and Electrical menus): a list of what the network node has found that looks like an ARMOR node and is not yet known here, with a button to search now and a link to the node's own panel.
- **Electrical:** each node's transfer switches (which source is in use, the state of both sides, whether it is closing, a fault), and a notice when a node has its switching disabled.
- **Network:** the list of outages now shows when each one ended, not only when it started and how long it lasted.
- **The radar did not show anything:** the bundled page that draws it could not fetch the rain and cloud services at all - Android's WebView blocks a `file://` page from making cross-origin requests unless that is explicitly turned on. Also logs its own errors now, and says on screen when a service could not be reached instead of staying silent.

## [0.3.9] - An eye to check what was typed, on the node's own screens

- **Eye on every password of a node's set-up** (the set-up code's secret, the administrator's password, the node's Wi-Fi, the broker): tap it to check what was typed instead of guessing. The app's own sign-in screen already had it; it was missing here.

## [0.3.8] - Configuring a node over Bluetooth no longer ends with the node vanishing

- **Real bug, reported by the user:** after giving a node the Wi-Fi of the house over Bluetooth, the node restarted and neither joined the Wi-Fi nor could be found again, and the app only said "open it by its address". The app now looks for the node again by Bluetooth after it restarts and reads, from its `hello`, whether it joined (its address and network) or why it did not (network not found, wrong password, or only "it did not connect"), with buttons to check again or to change the configuration.
- **Fixed address or DHCP on the Wi-Fi too:** the address block (DHCP or fixed address, mask, gateway, DNS) is offered whichever connection is chosen; before it was only shown for the cable.
- **The form is checked before it is sent:** a Wi-Fi name is needed, a Wi-Fi password has 8 to 63 characters, and a fixed address, mask and gateway must be valid and in the same network.
- Needs the node firmware that reports why it did not join (ARMOR-NODE-RADAR 0.3.2, ARMOR-NODE-SOLAR 0.1.1, ARMOR-NODE-ELECTRICAL 0.0.7); with an older firmware the app says only that it could not tell.
- **Tests:** the patch with a fixed address on Wi-Fi, the form checks and the reading of the outcome from the `hello`.

## [0.3.7] - A GitHub rate limit looked like a broken update check

- **Real bug, reported by the user:** checking for updates failed with "GitHub devolvió el código HTTP 403." - technically accurate, but it gave the operator no way to tell a genuine problem from GitHub's own unauthenticated rate limit (60 requests/hour, shared by every device on the same home network's public IP, not per-app or per-phone) simply being spent for the hour. `describeHttpFailure()` now reads the same `X-RateLimit-Remaining`/`X-RateLimit-Reset` headers GitHub's own response already carries and, only when they say the ceiling is genuinely spent, explains that in plain Spanish with a real estimate of when to try again - any other HTTP failure still reports its real status code plainly, nothing is hidden.
- **Tests:** 6 new JVM tests for the message itself (spent limit with/without a usable reset header, a reset timestamp already in the past, a genuine unrelated 403, budget still remaining, an unrelated HTTP status) - a pure function, no mocked `HttpURLConnection` needed.

## [0.3.6] - Checking GitHub for a new version

- **A real update channel, same design as HYDRA-UMC-ANDROID-CONTROL's own:** on every cold start the app asks GitHub's own release feed (`GET /repos/JuanenRac/ARMOR-ANDROID-CONTROL/releases/latest`) whether a newer *stable* semver tag exists, and offers it through a dialog and through a new *Más > Actualizaciones* screen. Nothing downloads or installs on its own: the operator has to tap Descargar e instalar, and Android's own package installer still makes the final signature check before replacing the app. A draft or prerelease tag is never offered.
- The APK is downloaded straight from that release's own asset (must be named exactly `ARMOR-ANDROID-CONTROL-release.apk`), verified to be a real Android package for this exact `applicationId` and genuinely newer than what is installed before the installer is ever opened; a real, bounded manual-redirect follow keeps GitHub's own required headers on the hop from `api.github.com`/`github.com` to its asset host. Uses `java.net.HttpURLConnection`, the same stdlib-only HTTP the rest of this app already talks to ARMOR-SERVER with - no new networking dependency.
- **Tests:** 7 on the JVM (stable-tag parsing and ordering, the release-metadata trust gate: rejects a non-stable tag, a missing asset, a non-HTTPS URL, a draft/prerelease, or a release that is not actually newer). The debug APK builds. The update flow itself has never run on a phone.

## [0.3.5]

- A GitHub Actions CI baseline (`.github/workflows/ci.yml`): validates the manifest, the version, CHANGELOG.md's heading, the seven README translations' structure and its own local Markdown links, then runs this project's real build/test through `tools/armor_project_tool.py build-test .` (vendored from ARMOR-COMMON, alongside `tools/armor_ci_validate.py` and `tools/_armor_readme_parity.py`, which do the manifest/docs checking).

## [0.3.4] - The local network

- **A *Red* screen** (in *Más*, and a tile on the Status screen): whether the internet is there and, when it is not, whose fault it is (the provider's or this side's), its latency and loss, the outages of the day, the devices of the network with their address, kind and maker (the ones nobody marked as known, and the ones with a port a house rarely wants open, stand out) and what changed. Reading only; it reads what ARMOR-NETWORK nodes report to the server.
- The alarms of the network (the internet or the local network down, a device that was never seen, two machines for one address, a port that opened, a node that went silent) have their own wording and wake the operator, like the solar and electrical ones.

## [0.3.3] - The electrical network

- **An *Eléctrica* screen** (in *Más*, and a tile on the Status screen): the power of the grid input, whether the house draws from the network or feeds it, every channel the electrical nodes measure (voltage, current, power, energy, frequency, power factor, the state of a switch) and the alarms of the meters, refreshed every five seconds while it is open. Reading only.
- **The alarms of the electrical nodes** (a meter's alarm, the mains out of range, the grid lost, a node that stopped answering, a fault of a source switch) have their own wording and wake the operator, like the solar ones.
- **An inverter's card** shows its second PV input and, for a parallel system, its units and the total power.
- **Tests:** 62 on the JVM (the electrical answers, the wording, the second input and the units, the new alarm codes); the debug APK builds. Not run on a phone.


## [0.3.2] - Configuring the three kinds of node over Bluetooth

- **One screen for the radar, the solar and the electrical node.** They answer the same Bluetooth protocol (the same service and characteristics), so *Configure a node* finds any of them by its `ARMOR-XXXXXX` name and sets its name, Wi-Fi, address, broker and Bluetooth mode. After connecting, the screen says **which kind of node** it is (the node declares it in its `hello`; a node that predates that is told by its identifier when it says so).
- **Plain words for what a node refuses:** asking a Wi-Fi-only board for the Ethernet cable, or leaving it with neither Wi-Fi nor its own access point, now says why instead of showing the field code.
- **Tests:** the kinds of node and the refusals are checked on the JVM with the rest of the protocol.
- **Not done:** the radio side has never talked to a node of any kind (no phone and no board have met yet).

## [0.3.1] - The names of the new inverter and battery models

- The solar screens name the models of the server's new catalogue (Axpert, PIP, Revo, InfiniSolar, LV5048, SunGoldPower, the Pylontech and Pytes families) and read an ANT-BMS combination (`ant-bms-24s-200a` shows as ANT-BMS 24S · 200 A); a model it does not know is shown by its identifier.
- A battery's screen shows its **health** (its capacity against new).

## [0.3.0] - Solar alarms wake the phone

- **A solar alarm is announced** like a device alarm, once when it is raised and whether or not the system is armed: an inverter fault (high), a battery that is low or that reports a protection acting (warning or high), and equipment that stopped answering (warning). The notice reads like the others (*ALARMA ALTA · Avería en un inversor solar · casa/axpert-1*), in the app and in the background watch. Acknowledging or clearing it announces nothing.
- **The Alarms screen names solar alarms** by the equipment's own name (the one declared in Studio) instead of its `node/device` path, and the four solar codes have their wording (*Avería en un inversor solar*, *Batería solar baja*, *Una batería solar avisa de un problema*, *Un equipo solar ha dejado de responder*).
- Tests: 55 (was 53). Not tried on a phone.

## [0.2.9] - Solar inverters and batteries in the app

- **A Solar screen** (*Más > Solar*, and a tile on the Status screen that shows the sun, the consumption and the batteries' charge): the sums the server makes (sun, consumption, batteries with their charge and whether they charge or discharge, whether the grid is present and the inverter's mode) and, below them, every inverter and every battery stack that has reported, with its numbers. It is refreshed every five seconds while it is open.
- **An inverter** shows the grid, the load, the panels, the battery side, the temperature and its warnings by name; **a battery** shows its charge, voltage, current, power, temperatures, the range of its cells with the spread in millivolts, capacities and cycles, an alarm line when a protection is acting, and, on demand, **every cell** with the highest and the lowest marked and the temperature sensors (an ANT-BMS lists them all).
- **Honest about the state of the data:** equipment declared in Studio that has not reported yet is listed as *waiting for data*; a device that has gone quiet says *sin señal*; a reading the server made up to try the menus says *ejemplo*. A field the server did not send shows a dash, never a zero.
- Tests: 53 (was 48), for the reading of the server's answer (inverter, battery with cells and sensors, totals, the waiting list, a null total, an odd or empty answer) and the wording. Exercised in an Android emulator against a local server with declared equipment and example readings; never against a real inverter or battery.

## [0.2.8] - Live radar, in 2D and in 3D

- **A Radar tab** in the bottom bar (second place): the site as Studio designed it, with the people the radars see moving on it, refreshed every second and a half while the tab is open. The design is read from the server (`GET /api/v1/site`): the ground, the buildings (walls, floors, gable and hip roofs), the objects on the ground, the cameras' and radars' fields, in the colours chosen in Studio.
- **2D**: north up, drag and pinch, double tap to centre, a 5 m grid and a scale bar; each person is a dot with their track number, a pulse when they count for the alarm and grey when an ignore zone hides them.
- **3D**: a real projection with depth: drag to turn, pinch to zoom, double tap to reset; the buildings with their roofs, trees, posts, masts and fences, the radars' fields on the ground and a standing figure for each person.
- The people are placed with the same rules as Studio's live radar map (which radar of the design produces which node's radar number, which side is positive x, the rated sector of each model), tested with the same numbers. A radar of the design that is not wired to a node in Studio shows nothing; a node that reports people no radar is wired to is said so on the screen. Not drawn on the phone yet: the ignore-zone rectangles, the trails, the doors and windows of the buildings and the devices' places.
- Tests: 48 (was 39), for the geometry and the reading of the site document. Exercised in an Android 14 emulator against a private server with a designed site and two simulated people walking (both views). Not run on a phone, and never with a real radar.

## [0.2.7] - A new look: icons first, plain words

- **A redesigned app** in the look of A.R.M.O.R. (the same dark surfaces and cyan as Studio) and with the structure of the other apps of the family: a splash with the mark, a top bar with the name, the state of the system and the connection, and a bottom bar of five icons (Status, Alarms, Devices, Cameras, More) that shows a word only under the one that is open.
- **Icons instead of text everywhere**: arming is one big power button on the status card; alarms, devices and cameras have an icon per kind (smoke, door, motion, plug, light, siren, lock...); the camera pad, photo, record and full-screen are icon buttons; devices are tiles with a switch.
- **Sign out** is an icon in the top bar, in *More* and in the account box, always asking first. New **account box** (user, server, connection, alerts with the app closed), a proper **About** with the mark, what the app does and who made it, and a launcher icon.
- **Fewer technical words**: no revision numbers, ports or ids on the screens; messages of the server and the network are turned into sentences ("Usuario o contraseña incorrectos", "No se puede conectar con el servidor. Comprueba que el móvil está en la misma wifi") and times are shown in the phone's time zone.
- The back button goes up one level. The sign-in screen has a show/hide password eye and keeps the last user.
- Tests: 39 (was 35), for the plain-words rules and the time zone. Nothing of the server's API changed. Checked in an Android 14 emulator against a local server (sign-in, status, alarms, More, settings, About); the cameras and devices screens were not exercised with real cameras or devices, and it was not run on a phone.

## [0.2.6] - Configure a field node over Bluetooth

- **Configurar un nodo por Bluetooth**, from the login screen and from *Más > Conexión*, so the same app does everything: it finds the nodes that advertise `ARMOR-xxxxxx`, connects (Android pairs when asked), creates the administrator of a new node with its set-up code (or with the fleet secret, from which it computes the code of the node's MAC) or signs in to one that has users, searches for Wi-Fi networks, and sets the node's name, the router's Wi-Fi or a fixed address, the broker and the Bluetooth mode, then restarts it. It is for nodes with no Ethernet cable or no address yet.
- New permissions: Bluetooth scan and connect (never used for location), and location only up to Android 11, where scanning needs it. The Bluetooth link is compiled and its framing, requests, set-up code and settings are unit-tested (35 tests, 10 new); it has **never run against a node or a phone**.

## [0.2.5] - Arm and disarm, alarms, devices and device alarms on the phone

- **Arm and disarm** from the phone, after a confirmation that says what changes; the server records it with the signed-in user's name.
- **Alarms menu:** what needs a person right now with the source (the device's own name), how serious and since when; acknowledge one or all; the closed record. The bottom bar shows how many are waiting.
- **Devices menu:** every sensor and actuator the server holds (smoke, gas, flood, door, window, motion, climate, plugs, lights, sirens, locks, valves) with its state, filters (all, sensors, actuators, needing attention) and On / Off / Toggle for what can be commanded. Devices are added and placed from Studio.
- **A smoke, CO, gas, flood or panic alarm wakes the phone** even while the system is disarmed, and a door, window, motion, glass-break or vibration alarm does while armed; the event is announced once. Node and camera alarms are not announced a second time.
- The overview shows the alarms waiting and the devices needing attention; the history reads device and alarm events. Recordings, history and connection are now under *Más* to keep the bottom bar at five places.
- An older server without alarms or devices keeps working: those screens stay empty instead of failing the refresh.
- 25 unit tests (was 7).

## [0.2.4] - PTZ that stops

- PTZ keys work by holding (press moves, release stops after at least 300 ms, repeated every second), commands go out in order, only failures are shown, and each camera tile has a PTZ toggle that shows the pad over the picture. Not run on a phone.

## [0.2.3] - History, alarms and camera health

- New **Historial** section (every alert, node, camera and mode change) and the radar list moved into **Estado**; camera tiles say when a camera does not answer.
- Alarm notifications: a node reaching HIGH, a camera that stops answering and, while armed, a node that goes offline or silent. An event is never announced twice and the first launch does not replay the history.
- Optional background watch (a foreground service with a permanent notification) that uses the current session; when it expires, or Android ends the service, it says so instead of failing silently.
- Everything refreshes every ten seconds while the app is on screen. 14 unit tests. **Not run on a phone**: the notification permission flow and the service lifecycle are unverified.

## [0.2.2]

- Plain HTTP is now accepted only towards private-LAN or loopback IPv4 literals; host names that
  merely look like a private address and addresses with leading zeros are refused.
- Applied the ARMOR look (near-black surfaces, cyan accent, amber for attention).
- Added unit tests for the endpoint-safety rules and documented the client boundary.

## [0.2.1]

- Added server IP, port, username and password login before the mobile console.
- Reused the ARMOR-SERVER HttpOnly Studio session for live-camera controls,
  PTZ, snapshots, recording and evidence; no operator token is requested or
  stored on the phone.

## [0.2.0]

- Replaced the Android shell with an ARMOR-SERVER mobile operator client.
- Added real MJPEG camera monitoring, PTZ, snapshots, recording control and
  evidence-library operations through the server session boundary.
- Added a project Gradle wrapper and endpoint-validation regression test.
