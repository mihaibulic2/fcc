# Reference Robot Bring-Up Guide (Team 201, 2026 software, roboRIO 2.0)

This guide takes you from a loose test board to a robot program running on the roboRIO 2.0, driven from a Windows laptop with an Xbox controller.

## What to bring

Only things the steps below actually use.

### Bring from home

- [ ] **Printed AprilTag 31, at the known size, mounted on something stiff** (cardboard or foam board). The Limelight check needs it (Section 6.4). Print page 34 of the official PDF at "Actual size" and measure the black square: it must be 6.5 in (165.1 mm). Write the measured size on the back.
- [ ] **Your Mac work pushed to GitHub.** Before you leave, push the `bot-challenge-reference` branch from the Mac. The Windows laptop at the shop pulls it (Section 7.1); anything not pushed will not be there.
- [ ] **NI account login (only if Game Tools 2026 is not already on the shop laptop).** An NI account is a free sign-in on ni.com, the company that makes the roboRIO. WPILib's Game Tools page says to log in or create an NI account before downloading the FRC Game Tools (Section 1.2). It does not mention a login for installing or using them. If Section 1.2's check shows Game Tools 2026 already installed, you do not need this.

### Gather at the shop

- [ ] **The Windows laptop and its charger.** Every step runs on it.
- [ ] **The laptop's administrator password.** Needed for installs, turning the firewall off, and changing network settings (Sections 1, 3.3, 4).
- [ ] **School Wi-Fi access on the laptop.** The first build downloads libraries, and Tuner X downloads motor firmware (Sections 5.3, 7.3).
- [ ] **USB flash drive.** The code writes its log files to a USB stick plugged into the roboRIO (Section 7.6).
- [ ] **microSD card reader that plugs into the laptop** (a microSD-to-USB dongle; WPILib says these work well). Only needed if you have to re-image the roboRIO (Section 3). The card itself is already inside the roboRIO.
  - Card facts from WPILib: the roboRIO 2.0 boots from a microSD card, "supports all microSD cards", and a card of **2 GB or more** is recommended. I found no NI or WPILib statement of the card size or type that ships in the roboRIO 2.0. UNVERIFIED.
- [ ] **Spare microSD card (2 GB or larger).** Lets you image the spare and keep the original as a fallback (Section 3.1). The docs do not mention spares; this is my recommendation.
- [ ] **USB A-to-B cable** ("printer cable"). Tethers the laptop to the roboRIO's USB Device port (Path A).
- [ ] **Ethernet cable.** Tethers the laptop to the radio's DS port (Path B, Sections 4 and 6).
- [ ] **Limelight USB-C cable** (laptop end to fit the laptop). For flashing or reaching a Limelight 3, 3G, or 4 (Section 6). A Limelight 2/2+ needs a USB-to-micro-USB cable instead.
- [ ] **Xbox controller** (with its USB cable if it is wired). Drives the robot (Section 8).
- [ ] **Charged FRC battery.** Powers the board (Section 2.3).
- [ ] **Ruler.** To re-check the tag's black square if detection looks wrong (Section 6.4).

## How to use this guide

Work through the sections in order. Sections marked **OPTIONAL** start with "How to tell if you can skip this". If the check passes, skip the section.

Marks used in this guide:

- **UNVERIFIED**: I could not confirm this from an official source. Treat it as a hint, not a fact.
- **If your X is ...**: the step depends on hardware we have not confirmed (radio model, Limelight model). Pick the branch that matches what is on the board.

Facts about this project that the guide relies on:

- Team number: **201**. It is already set in `robot/2027-challenge/.wpilib/wpilib_preferences.json`.
- For team 201 the robot network is `10.2.1.x`. roboRIO is `10.2.1.2`, radio is `10.2.1.1`, Limelight will be `10.2.1.11`.
- Software: WPILib / GradleRIO **2026.2.1**, CTRE Phoenix 6 (vendordep version 26.1.3), AdvantageKit.
- Code location: repo `feds-central`, branch `bot-challenge-reference`, folder `robot/2027-challenge`.
- The driver Xbox controller is read from **port 0** in `RobotContainer.java` at the time of writing (port 1 is an operator controller).

## Contents

1. Check the software on the shop laptop (install only if missing)
2. Safety and wiring check before power-on
3. OPTIONAL: Image the roboRIO and set the team number
4. OPTIONAL: Configure the radio
5. OPTIONAL: Motor firmware and CAN ID (Phoenix Tuner X)
6. OPTIONAL: Limelight setup and printing AprilTag 31
7. Get the code, build it, deploy it
8. Driver Station: connect, enable, disable, emergency stop
9. Dashboard (Elastic): confirm data from the robot
10. Leave the shop laptop ready for students
11. Tuning the end effector (placeholder)
12. Final verification run (placeholder)
13. Sources

## How the laptop connects to the robot

There are two ways. Use the first one unless a step says otherwise.

**Path A: USB cable, laptop to roboRIO (simplest).**

- The USB A-to-B cable from the laptop to the roboRIO's USB Device port (USB Type B, the square-ish "printer" connector).
- Over USB the roboRIO is always at `172.22.11.2`. It also answers to `roboRIO-201-FRC.local`.
- This path works with or without the radio. Use it to set the team number (Section 3).
- Limitation: over USB the laptop cannot reach the Limelight's web page. Use Path B or the Limelight's own USB cable for Limelight setup (Section 6).

**Path B: Ethernet cable, laptop to the radio's DS port.**

- If your radio is a VH-109: laptop Ethernet goes into the port labeled **DS**. The roboRIO goes into the port labeled **RIO**. The Limelight goes into **AUX1** or **AUX2**.
- The radio hands out addresses (DHCP), so the laptop's Ethernet adapter must be set to "Obtain an IP address automatically".
- UNVERIFIED: I found no official Vivid-Hosting page that says "tethered driving through the DS port works with no access point". Third-party docs (PhotonVision) recommend exactly this tether. If it does not work, fall back to Path A.
- Use this path when you need the laptop, the roboRIO, and the Limelight on one network.

---

## 1. Check the software on the shop laptop (install only if missing)

The shop laptop already drives the team's robot, so most of this is almost certainly installed. **Checking is the main path.** For each item, do the **Check** step. Only if the check fails, do the **Only if missing** steps under it.

Quick checklist (details below):

- [ ] WPILib 2026: the folder `C:\Users\Public\wpilib\2026` exists and the "2026 WPILib VS Code" opens (1.1).
- [ ] FRC Driver Station and roboRIO Imaging Tool are in the Start menu, 2026 version (1.2).
- [ ] Phoenix Tuner X opens (1.3).
- [ ] Elastic is listed under `WPILib: Start Tool` (1.4).
- [ ] `git --version` works (1.5).

If you do need to install something, do it while you have school internet. Some downloads are large (the WPILib installer is about 2.4 GB). The laptop must be 64-bit Windows 10 or 11.

### 1.1 WPILib 2026.2.1 (includes VS Code, the Java JDK, and Elastic)

**Check:**

1. Open File Explorer.
2. Paste this into the address bar and press Enter:

   ```
   C:\Users\Public\wpilib\2026
   ```

3. If the folder exists and has a `jdk` folder inside it, WPILib 2026 is installed.
4. To see which 2026 version: open the WPILib VS Code (desktop shortcut with "WPILib VS Code" and "2026" in the name, NOT a regular VS Code). Press `Ctrl+Shift+X` to open Extensions. Find the extension named "WPILib". Its version should read `2026.2.1`. UNVERIFIED that the extension version always matches the installer version.
5. If it is a 2026 version older than 2026.2.1, the build in Section 7 will still download 2026.2.1 parts from the internet. Install 2026.2.1 anyway if you have time, because it also updates the bundled JDK and tools.

**Only if missing, install it:**

1. Go to https://github.com/wpilibsuite/allwpilib/releases/latest/ and find the Downloads section. Download the **Windows** file. The file is named:

   ```
   WPILib_Windows-2026.2.1.iso
   ```

2. Right-click the `.iso` file and choose **Mount**. (On Windows 11 you may need **Show more options** first. If there is no Mount option, extract it with 7-Zip.)
3. In the mounted drive, double-click `WPILibInstaller.exe`.
4. If Windows shows "Windows protected your PC", click **More info**, then **Run anyway**.
5. Click **Start**.
6. Choose **Everything**.
7. Choose **Install for all Users** if you have an admin password for this laptop (Windows will ask). Otherwise choose **Install for this User**.
8. On the VS Code screen choose **Download for this computer only**. Click **Next** when the download finishes.
9. Wait for the progress bar. Click **Finish**.
10. Reboot the laptop.

**It worked if:** `C:\Users\Public\wpilib\2026\jdk` exists, and there is a desktop shortcut for the WPILib VS Code 2026 and a desktop folder named "2026 WPILib Tools".

### 1.2 FRC Game Tools 2026 (Driver Station and roboRIO Imaging Tool)

**Check:**

1. Press the Windows key and type `FRC Driver Station`. If it shows up, the Game Tools are installed.
2. To check the year: press the Windows key, type `Installed apps` (Windows 11) or `Add or remove programs` (Windows 10), open it, and search for `NI` or `FRC`. Look for an entry that mentions 2026. UNVERIFIED: the exact entry name.
3. If you only find an older year (2025 or earlier), install 2026. If you find 2026, skip the install steps.

**Only if missing (or older than 2026), install it:**

1. If an older year is installed, uninstall it first: in Add or Remove Programs find **NI Software**, click **Uninstall**, clear the **Products Only** checkbox, tick the checkbox to the left of **Name** to select everything, click **Remove**, and reboot if asked.
2. Go to https://www.ni.com/en/support/downloads/drivers/download.frc-game-tools.html
3. Log in or create a free NI account.
4. Click **Download** (online installer). Run the downloaded file. Click **Yes** on the Windows security prompt.
5. If it says .NET Framework 4.6.2 must be installed, follow its prompts, reboot, and run the installer again.
6. On **Additional Software**: leave everything selected, click **Next**.
7. On **License Agreements**: select "I accept...", click **Next**.
8. On **Disable Windows Fast Startup**: leave it as it is, click **Next**. (Fast Startup can interfere with the drivers used to image the roboRIO.)
9. On **Review Summary**: click **Next**. Wait. Click **Next** when done.
10. If asked, click **Reboot Now**.

**It worked if:** "FRC Driver Station" and "roboRIO Imaging Tool" both appear in the Start menu.

### 1.3 Phoenix Tuner X (motor setup)

**Check:** Press the Windows key and type `Phoenix Tuner X`. If it appears, it is installed. Open it; if the Microsoft Store offers an update, take it.

**Only if missing, install it:**

1. Open https://apps.microsoft.com/detail/9NVV4PWDW27Z and click **Get** / **Install** (it opens the Microsoft Store app).
2. CTRE lists Windows 11 (21H2 or newer) as supported. If the laptop is Windows 10: UNVERIFIED whether the Store install works. CTRE also offers a Phoenix offline installer and `winget` (see the Tuner X page in Sources).

**It worked if:** Phoenix Tuner X opens and shows a Devices screen.

### 1.4 Elastic (dashboard)

Elastic ships with WPILib. Nothing extra to install.

**Check:** Open the WPILib VS Code. Press `Ctrl+Shift+P`, type `WPILib: Start Tool`, press Enter. "Elastic" should be in the list. (The "2026 WPILib Tools" desktop folder may also contain an Elastic shortcut. UNVERIFIED.)

### 1.5 Git

**Check:** Open PowerShell (Windows key, type `PowerShell`, Enter) and run:

```powershell
git --version
```

If it prints `git version 2.something`, git is installed. If it says the term is not recognized, install it.

**Only if missing, install it:** Download "Git for Windows" from https://git-scm.com/download/win, run it, and accept the defaults. Close and reopen PowerShell afterward, then run `git --version` again.

The build also uses git (to stamp the git commit into the program), so git must work from the same PowerShell window you build in.

### 1.6 Known issue: "PKIX path building failed"

This comes from the team's own experience, not an official source:

- If the build uses a separately installed Java 17 older than 17.0.14, downloading from `frcmaven` fails with `PKIX path building failed`.
- The JDK bundled with WPILib 2026.2.1 works. Section 7 tells you exactly how to make the build use it.
- General cause of this error (from general Java docs, not FRC docs): the Java install does not trust the website's certificate. A school network that inspects HTTPS traffic can cause the same error even with a good JDK. If you still see it after using the WPILib JDK, try a different internet connection (for example a phone hotspot).

---

## 2. Safety and wiring check before power-on

Do this with the battery **unplugged**.

### 2.1 Safety rules for the whole evening

1. The main breaker is the robot's power switch. To turn power ON, push the lever on top of the 120A breaker down until it latches into the ridge. To turn power OFF, press the red button on the breaker; the lever pops up. UNVERIFIED: the "red button turns it off" detail is common FRC practice but I did not find it in an official source.
2. The sure way to kill power is to unplug the battery's large red connector (Anderson connector). Know where it is before you start.
3. If you hear repeated clicking or see or smell smoke, turn power off immediately. Clicking usually means breakers are tripping.
4. Keep hands, sleeves, hair, and cables away from the roller whenever the robot is enabled.
5. In the Driver Station: **Enter** disables the robot. **Space bar** is the emergency stop and works even if the Driver Station window is not in focus. Keep one hand near the keyboard whenever the robot is enabled.
6. Do not turn power off while code is being deployed (Section 7). It can corrupt the roboRIO.
7. Have a second person look over the wiring if you can. WPILib recommends that someone who did not do the wiring checks it.

### 2.2 Wiring checklist (CTRE PDP)

Check each item. Fix anything that is wrong before plugging in the battery.

**Main power**

- [ ] Battery red (+) lead goes to the 120A main breaker's **BAT** side.
- [ ] A red 6 AWG wire goes from the breaker's **AUX** side to the PDP's red (+) main input.
- [ ] Battery black (-) lead goes straight to the PDP's black (-) main input.
- [ ] All big lug connections are tight (they should not rotate by hand) and insulated with tape or heat shrink. No bare metal can touch other metal.
- [ ] The breaker is OFF (lever up / not latched).

**roboRIO**

- [ ] The roboRIO is powered from the PDP's dedicated roboRIO output (it has a 10A fuse), with 18 AWG red/black wire.
- [ ] At the roboRIO's power connector: red goes to **V**, black goes to **C**.
- [ ] The roboRIO's power connector is fully seated (its 4 screws are tight).

**Radio** (skip if no radio is on the board)

- If your radio is a VH-109, it is powered one of these ways:
  - [ ] Vivid-Hosting PoE cable: powered from a protected PDP output, and its Ethernet plug goes into the radio's **RIO** port. The roboRIO's Ethernet plugs into the PoE cable.
  - [ ] Or 12V wired to the radio's Weidmuller (green screw/push terminal) power input from a protected PDP output.
- UNVERIFIED: which PDP output and fuse/breaker is right for the radio on a PDP. WPILib's 2026 wiring guide shows it on a 10A fused output of the newer REV PDH, not the PDP. If unsure, ask whoever built the board.

**Motor (Falcon 500 or Kraken X60)**

- [ ] Motor red (+) and black (-) power leads go to one PDP output channel: red to the red (+) terminal, black to the black (-) terminal.
- [ ] That channel has a 40A breaker installed in its slot.
- [ ] No bare copper sticks out of the PDP terminals.

**Limelight** (skip if not on the board)

- [ ] Two 18-20 AWG wires go from the Limelight's power input to a PDP output with a **5A** breaker (Limelight 2/2+, 3, 3G). For a Limelight 4 the docs allow 5A or 10A.
- [ ] If your Limelight is a 4: it must be powered through its Weidmuller power input. Limelight says PoE is no longer supported.
- [ ] Ethernet goes from the Limelight to the radio (AUX1 or AUX2 on a VH-109).

**CAN bus** (the motor's control wires)

- [ ] It is one chain: roboRIO CAN port, then the motor, then the PDP. No branches.
- [ ] Yellow connects to yellow (CAN High). Green connects to green (CAN Low). Never yellow to green.
- [ ] At the roboRIO, each CAN wire is fully inserted (hold the small white button while inserting, then tug gently; the wire must not come out).
- [ ] The PDP's CAN termination jumper is in the **ON** position (it ships ON). This is right when the PDP is at the end of the chain.

**Board**

- [ ] No loose screws, nuts, or wire clippings on the board.
- [ ] The roller can spin freely and nothing is in its way.
- [ ] The board is stable and will not move when the roller spins.

### 2.3 First power-on

1. Plug in a charged battery.
2. Turn the main breaker ON.
3. Watch and listen for 10 seconds. Clicking, smoke, or a burning smell: turn it OFF at once.
4. You should see:
   - roboRIO: its power LED lights.
   - Motor (Talon FX status LEDs, before any robot code is running): **blinking alternating orange** means "CAN is good, but no Phoenix robot program is running". That is normal now. **Blinking alternating red** means the motor sees no CAN signal (check the yellow/green chain). **LEDs off** means no power.
   - Radio (VH-109): **PWR** solid. **SYS** off while booting, then blinking slowly (once per second). Slow SYS blink means "not linked to a field access point", which is normal on a bench.
   - Limelight: its status LEDs light.

---

## 3. OPTIONAL: Image the roboRIO 2.0 and set the team number

The roboRIO 2.0 boots from the microSD card inside it. "Imaging" means writing a new image file onto that card with the laptop, then putting the card back. The roboRIO Imaging Tool is only used to find the image file and to set the team number. It cannot write the roboRIO 2.0 image itself; WPILib says that is not supported.

### How to tell if you can skip this

1. Connect the laptop to the roboRIO with the USB A-to-B cable (Path A). Wait about 1 minute after power-on.
2. Open a web browser and go to:

   ```
   http://172.22.11.2/
   ```

3. The roboRIO web page opens on **System Configuration**. Under System Settings, look at:
   - **Image version**: it must contain `2026`. UNVERIFIED: the exact version string. WPILib says the 2026 kickoff image works with WPILib 2026.2.1, so any 2026 image is fine.
   - **Hostname**: it must be `roboRIO-201-FRC`.
4. If both are right, **skip to Section 4**.
5. If the image is 2026 but the hostname has a different number: only do 3.2 (set the team number).
6. If the page does not open at all, see 3.3 first. If it still does not open, the card may hold no valid image: do 3.1.

### 3.1 Write the 2026 image to the microSD card

You need: the microSD card reader, balenaEtcher (download from https://etcher.balena.io/ and install it before you start), and ideally the spare microSD card (see "What to bring").

1. Turn the robot OFF (main breaker). Insert and remove the card only with power off. (WPILib: removing it while powered makes the roboRIO hang. It does no damage, but needs a reset afterward.)
2. Push the microSD card in the roboRIO's slot to release it, and take it out. UNVERIFIED: that the slot is push-to-release; if it does not move when pushed, pull it straight out gently.
3. Decide which card to write:
   - If you brought a spare card: write the image to the spare. Keep the original card safe and labeled.
   - If not: write to the original card. Its old contents will be erased.
4. On the laptop, open **roboRIO Imaging Tool**. Click the **SD** button. A Windows Explorer window opens on the **SD Images** folder.
5. Find the newest file named like `FRC_roboRIO2_2026_<version>.img.zip`. (Only the "2026" part of the name is confirmed by WPILib; pick the highest version number if there are several.)
6. Put the card into the card reader and plug the reader into the laptop.
7. Open balenaEtcher (if it asks for administrator permission, allow it).
8. Click **Flash from file** and pick the `.img.zip` file from step 5.
9. Click **Select target** and pick the microSD card. Check the size shown matches the card, so you do not erase a different drive.
10. Click **Flash**. Wait until it says the flash is complete.
11. If Windows pops up "You need to format the disk..." click **Cancel**. Formatting erases the image and you would have to write it again.
12. Eject the card reader and take the card out.
13. With the robot still OFF, push the card fully into the roboRIO's slot. The roboRIO 2.0 will not boot or work correctly unless the card is fully inserted.
14. Turn the robot ON. Connect USB (Path A).
15. Writing the image does **not** set the team number. Do 3.2 now.

**If the roboRIO does not come up after this** (no web page at `172.22.11.2` after 2 minutes): turn the robot off, reseat the card fully, turn it on. If it still fails, write the image again, then try the other card.

### 3.2 Set the team number

1. Connect USB (Path A). Open **roboRIO Imaging Tool**. If it misbehaves, right-click it and choose **Run as administrator**.
2. The tool scans. Click your roboRIO in the top-left box.
3. Click **Edit Startup Settings**.
4. In **Team Number**, type `201`. Click **Apply**.
5. Press the **Reset** button on the roboRIO.
6. Repeat the "How to tell if you can skip this" check. Image version should contain `2026`. Hostname should be `roboRIO-201-FRC`.

(Alternative: WPILib also has a "RoboRIO Team Number Setter" tool in its tools list.)

### 3.3 If the roboRIO is not found

Try these in order:

1. Run the Imaging Tool as administrator.
2. Open `http://172.22.11.2/` in a browser. If it does not load, open Control Panel's network adapters and check that an NI USB network adapter is listed. If it is missing, reinstall the Game Tools.
3. Turn off Wi-Fi and other network adapters temporarily.
4. Turn off the Windows firewall temporarily (turn it back on when you leave).
5. Try another USB cable or USB port.
6. If the laptop's computer name has special characters or is very long, rename it (Windows 11: Settings > System > About > Rename this PC).
7. Turn the robot off, check the microSD card is fully inserted, turn it on again.

---

## 4. OPTIONAL: Configure the radio

You only need the radio for Path B and for the Limelight. If your board has no radio, skip this section and use Path A.

### How to tell if you can skip this

These steps are for a **VH-109**. Check the label on the radio.

- If your radio is not a VH-109 (for example an older OpenMesh OM5P): stop. This guide does not cover it. See the WPILib radio page in Sources.

For a VH-109:

1. Make sure the roboRIO is plugged into the radio's **RIO** port and powered.
2. Plug the laptop's Ethernet into the radio's **DS** port. Turn off the laptop's Wi-Fi.
3. Open a browser and go to:

   ```
   http://10.2.1.1/
   ```

4. If the radio's configuration page opens and shows **Team Number** `201` with **Robot Radio Mode** selected, the radio is configured. Look at the firmware version at the bottom of the page. If it is 1.3.0 or newer, **skip to Section 5**. (For official 2026 events the radio needs 2.0.0 or newer, but WPILib says 1.3.0+ is fine for home practice.)
5. If the page does not open, continue with 4.1.

### 4.1 Open the configuration page

1. Laptop Ethernet into the radio's **DS** port. Radio powered.
2. In the browser, go to:

   ```
   http://radio.local/
   ```

3. If that fails, try in this order:
   1. Disconnect other connections (turn off Wi-Fi).
   2. Temporarily turn off the Windows firewall.
   3. Set a static IP on the laptop's Ethernet adapter (steps below), then go to `http://192.168.69.1/`.

**To set the static IP on Windows:**

1. Press the Windows key, type `View network connections`, press Enter.
2. Right-click your **Ethernet** adapter, choose **Properties**.
3. Select **Internet Protocol Version 4 (TCP/IPv4)**, click **Properties**.
4. Choose **Use the following IP address**:
   - IP address: `192.168.69.2`
   - Subnet mask: `255.255.255.0`
   - Default gateway: leave blank
5. Choose **Use the following DNS server addresses**: leave blank (or `192.168.69.1`).
6. Click **OK**, then **Close**.

You will undo this in step 4.4. Do not forget.

(Vivid-Hosting also has a "Network Assistant" tool that sets this for you. Link in Sources.)

### 4.2 Update firmware (only if older than 1.3.0)

1. Look at the version at the bottom of the configuration page. If no version shows, it is older than 1.2.0.
2. Go to the Vivid-Hosting Firmware Releases page (Sources). Choose the **Radio Variant** firmware for your current version and download it.
3. Copy the **SHA-256** value shown under the download.
4. On the radio page, in the Firmware Upload section at the bottom, paste it into **Checksum**.
5. Click **Browse**, pick the downloaded file. Click **Upload**.
6. Wait 2 to 3 minutes. **Do not remove power.**
7. **It worked if:** **PWR** is solid and **SYS** blinks slowly (once per second). Reload the page and confirm the new version.

### 4.3 Configure for the robot

On the configuration page:

1. Select **Robot Radio Mode**.
2. **Team Number**: `201`.
3. **SSID Suffix**: leave blank (optional).
4. **WPA Key For 6GHz Connection**: type a password and write it down.
5. **WPA Key For 2.4GHz Access Point**: type a password and write it down.
6. Leave **Enable SystemCore Mode** unchecked. This board uses a roboRIO, not a Systemcore.
7. Click **Configure**.
8. Wait for the radio to restart (PWR solid, SYS blinking slowly).

### 4.4 Put the laptop back on automatic addressing

1. Open the Ethernet adapter's **Internet Protocol Version 4 (TCP/IPv4)** properties again (same steps as 4.1).
2. Choose **Obtain an IP address automatically** and **Obtain DNS server address automatically**.
3. Click **OK**, **Close**.
4. Unplug and replug the Ethernet cable.

**It worked if:** `http://10.2.1.1/` opens the radio page, and `http://roboRIO-201-FRC.local/` opens the roboRIO page.

Note: with only one VH-109 and no access point, Wi-Fi driving is not available. Vivid-Hosting has a 2.4 GHz standalone mode (DIP switch 3 ON) but does not recommend it. Stay on the Ethernet tether.

---

## 5. OPTIONAL: Motor firmware and CAN ID (Phoenix Tuner X)

### How to tell if you can skip this

Do steps 5.1 and 5.2 every time. They only look. Then:

- If the motor's card is **green** (latest firmware) and its ID matches what the code expects (5.4), skip 5.3 and 5.4.

### 5.1 Connect Tuner X to the roboRIO

1. Connect the laptop by USB (Path A). Robot powered on.
2. Open **Phoenix Tuner X**.
3. Open the flyout menu at the upper left. There is a dropdown/textbox for the robot address. Click the arrow next to it and choose **roboRIO USB** (this means `172.22.11.2`).
   - If you are on Path B instead, type `10.2.1.2`.
4. If no robot code with Phoenix has been deployed yet (likely, if you just imaged the roboRIO), find the **Temporary Diagnostics (FRC)** section and click **Run Temporary Diagnostic Server**.
5. Go to the **Devices** page.

### 5.2 Confirm the motor is on the CAN bus

1. The motor should appear as a device card. It is a Talon FX. The card shows its name, model, ID, and firmware.
2. Card color tells you its state:
   - **Green**: latest firmware.
   - **Yellow**: newer firmware is available.
   - **Purple**: unexpected or beta firmware.
   - **Red**: duplicate ID (two devices with the same ID).
   - **Blue**: Tuner could not fetch the firmware list (usually no internet on the laptop).
3. Note which motor it is. The model text should say Falcon 500 or Kraken X60. UNVERIFIED: the exact wording on the card.
4. The PDP may also show up as a device. That is fine.

**If the motor does not appear:**

1. Look at the motor's LEDs. **Blinking alternating red** = no CAN signal: check that yellow goes to yellow, green to green, all connectors seated, and the chain runs roboRIO to motor to PDP.
2. Confirm the PDP termination jumper is ON.
3. Make sure you clicked **Run Temporary Diagnostic Server** (or that a robot program using Phoenix is running).

### 5.3 Update the motor firmware

CTRE says you need both the 2026 Phoenix 6 software and 2026 firmware to use the 2026 features. The code uses the 2026 Phoenix library, so put 2026 firmware on the motor.

1. On the Devices page, tick the checkbox in the top-right corner of the motor's card.
2. Click the checkmark icon in the top right of the page. The field-upgrade dialog opens.
3. In the year selector at the top left, choose **2026**.
4. Click **Update to latest**.
5. Wait. Do not power off. The laptop needs internet to download the firmware.
6. **It worked if:** the card turns **green**.

### 5.4 Set the CAN ID

**All seven motors get the SAME CAN ID.** You set it once, here, in Tuner X. Students do not change it; every group's code uses this one number.

Facts:

- CTRE says all its production hardware ships with device ID **0**, and suggests starting your own IDs at **1** so a brand-new device added later does not clash. (Source: CTRE's Phoenix 5-era "Bring Up: CAN Bus" page. I did not find the same sentence in the Phoenix 6 docs.)
- Allowed IDs are 0 to 62.
- Two devices of the same type with the same ID on one bus show as a **red** card in Tuner X. On this fixture there is only one motor on the bus at a time, so the shared ID is fine.

Steps:

1. Pick the ID. If `robot/2027-challenge/src/main/java/frc/robot/RobotMap.java` already has an end effector / roller motor ID, use that. Otherwise choose one (for example `1`, following CTRE's suggestion) and tell whoever writes the code.
2. In Tuner X, click the motor's card to open its details page.
3. In the **ID** textbox, type the ID.
4. Click **Set**.
5. **It worked if:** the card shows the new ID and is not red.
6. To check which physical motor a card belongs to, use the **Blink** feature on the details page; the motor's LEDs flash fast.
7. **Write the ID down.** Students are asked to find it as part of getting to know the hardware, and you need it for Section 10. CAN ID: `______`
8. If a different motor (Falcon 500 or Kraken X60) is swapped onto the fixture later, repeat 5.1 to 5.4 for it with the **same** ID.

---

## 6. OPTIONAL: Limelight setup and printing AprilTag 31

The robot code will set the camera's position on the robot. In the Limelight itself you only need: current software, team number, a fixed IP address, and an AprilTag pipeline with the right family, tag size, and 3D turned on.

### 6.0 Which Limelight do you have?

Check the label. Facts from the Limelight docs:

- **Limelight 4**: black aluminum case, USB-C port, Gigabit Ethernet, Weidmuller power input. No green LED ring.
- **Limelight 3G**: black aluminum case, USB-C port, no green LED ring.
- **Limelight 3**: has a ring of green LEDs (600 lumens), USB-C.
- **Limelight 2 / 2+**: green LEDs, micro-USB port for flashing.

The team's 2026 robot used a Limelight 3 and a Limelight 4, so the board probably has one of those. UNVERIFIED.

### How to tell if you can skip this

1. Put the laptop on Path B (Ethernet to the radio's DS port), with the Limelight plugged into the radio and powered.
2. Open a browser and go to:

   ```
   http://10.2.1.11:5801/
   ```

3. If the Limelight page opens, look at the **Settings** tab. If **Team Number** is `201` and the IP is static `10.2.1.11`, skip 6.1 and 6.2.
4. Check the LimelightOS version shown in the interface. The latest versions as of this writing (Limelight downloads page):
   - Limelight 3, 3G, 4: **2026.1** (released 4/21/26)
   - Limelight 2, 2+: **2026.0** (released 1/23/26)
   If yours matches, skip 6.1.
5. Always do 6.3 (pipeline) and 6.4 (tag). A pipeline that already exists still needs its settings checked.

If `10.2.1.11:5801` does not open, try `http://limelight.local:5801/`. If neither works, use the Limelight's USB cable:

- If your Limelight is a 3G or 4: connect a USB-C cable from the laptop to the Limelight, then open `http://172.28.0.1:5801/` (this is the Windows address). If your Limelight is a 4, keep it powered from the board too; USB alone may not supply enough power.
- If your Limelight is a 3 or a 2/2+: the docs I found do not list a USB address for these. Use Path B, or the Limelight Hardware Manager (6.1, step 2) to find it on the network.

### 6.1 Update LimelightOS (only if outdated)

**Warning: updating erases all pipelines on the Limelight.** If it has pipelines someone else needs, download them first (there is a download button next to each pipeline name).

1. Go to https://docs.limelightvision.io/docs/resources/downloads
2. Download **Limelight Hardware Manager 2.0.10 - WINDOWS** (`LimelightHardwareManagerSetup2_0_10.exe`) and install it.
3. Download the latest LimelightOS image for your model (see versions above).
4. Power OFF the Limelight (unplug its power, or turn off the robot).
5. Put the Limelight into flash mode:
   - If your Limelight is a 4 or 3G: **hold the config button** while plugging a USB-C cable from the laptop into the Limelight.
   - If your Limelight is a 3: plug in the USB-C cable. It enters flash mode by itself.
   - If your Limelight is a 2 or 2+: plug in a USB-to-micro-USB cable. It enters flash mode by itself.
6. Open Limelight Hardware Manager. Go to the **Flash OS** tab.
7. Select the OS image you downloaded. Wait for it to extract.
8. Click **Refresh Device List**. Select your Limelight.
9. Click **Flash Device**. Wait until it finishes.
10. Unplug the USB cable. Power the Limelight back on from the board.

### 6.2 Team number and fixed IP address

1. Open the Limelight web page (Path B: `http://limelight.local:5801/`, or use Limelight Hardware Manager: scan, then double-click your Limelight).
2. Go to the **Settings** tab.
3. **Team Number**: type `201`, click **Update Team Number**.
4. **IP Assignment**: choose **Static**. Then:
   - IP address: `10.2.1.11`
   - Netmask: `255.255.255.0`
   - Gateway: `10.2.1.1`
5. Click **Update**.
6. Power-cycle the robot (main breaker OFF, wait 5 seconds, ON).
7. **It worked if:** `http://10.2.1.11:5801/` opens the Limelight page, and `http://10.2.1.11:5800/` shows the camera stream.

To undo a bad IP setting: hold the Limelight's config button for 10 seconds after it boots. It goes back to automatic addressing.

### 6.3 AprilTag pipeline

1. Open `http://10.2.1.11:5801/`.
2. Use pipeline **0** (the robot code normally starts on pipeline 0. UNVERIFIED for this project's code; confirm with whoever writes the vision code).
3. **Input** tab: set **Pipeline Type** to **Fiducial Markers**. LEDs (if your model has them): off.
4. **Standard** tab:
   - **Family**: **AprilTag Classic 36h11**.
   - **Marker Size**: the size of the printed tag's black square in **millimeters**. For a tag printed per 6.4 this is `165.1`. If your printed tag measures differently, type what you measured.
   - **ID Filters**: `31` (optional; it makes the Limelight ignore other tags).
5. **Advanced** tab: turn on **Full 3D Targeting**. UNVERIFIED: the name and location come from another team's setup notes, not from Limelight's docs. If you do not see it, look for any setting with "3D" in its name on the pipeline tabs.
6. Do not set the camera position ("limelight pose in robot space") here. The robot code sets it.
7. Save the pipeline if the interface asks (UNVERIFIED whether it auto-saves).
8. **It worked if:** hold the printed tag (6.4) about 1 to 2 meters in front of the camera. The stream shows a box around the tag with the ID 31.

### 6.4 Print AprilTag 31 at a known size

1. Download the official 2026 tag PDF:

   ```
   https://firstfrc.blob.core.windows.net/frc2026/FieldAssets/2026-apriltag-images-user-guide.pdf
   ```

2. Tag ID 31 is on **page 34** of that PDF (one tag per page).
3. Open the PDF in a PDF reader app (Adobe Acrobat Reader is better than a web browser, which may rescale it).
4. Print **page 34 only**, on Letter paper, with scale set to **Actual size** or **Scale: 100%**. Do not use "Fit to page".
5. Measure the black square with a ruler. It must be **6.5 in x 6.5 in (165.1 mm x 165.1 mm)**. If it is not, the printer scaled it: fix the print settings, or type your measured size in mm into **Marker Size** (6.3) and tell whoever writes the code.
6. Mount the paper flat on something rigid (cardboard, foam board). The math assumes the tag is perfectly flat. Avoid putting it in a plastic sleeve: it reflects light.
7. Keep the white area around the black square. Do not trim it.

---

## 7. Get the code, build it, deploy it

### 7.1 Get the code onto the laptop

Before you leave home: on the Mac, commit and push your work to the `bot-challenge-reference` branch.

The shop laptop should have **one** `feds-central` clone that you and every student group use all week. Use that clone; do not make a second one.

1. Find the clone. On the shop laptop, open File Explorer and look for a folder named `feds-central` (try `C:\Users\<your user>\feds-central`, the Documents folder, and the Desktop). It contains a `robot` folder and a `.git` folder (the `.git` folder may be hidden).
2. Write the full path down here: `______________________________`. You will need it in Section 10.
3. Open PowerShell and go there (replace the path with yours):

   ```powershell
   cd C:\Users\<your user>\feds-central
   git status
   ```

**If there is no clone on the laptop**, make one in your user folder:

```powershell
cd $HOME
git clone https://github.com/feds201/feds-central.git
cd feds-central
```

**If `git status` lists changed or untracked files**, someone left work in this copy. Do not delete it. Put it aside with a stash (this keeps it and can be brought back later):

```powershell
git stash push --include-untracked -m "left on shop laptop"
git status
```

`git status` should now say "nothing to commit, working tree clean".

**When the tree is clean**, get your branch:

```powershell
git fetch
git checkout bot-challenge-reference
git pull
cd robot\2027-challenge
```

**It worked if:** this command prints the same commit you pushed from the Mac (compare the first 7 characters with `git log -1 --oneline` on the Mac):

```powershell
git log -1 --oneline
```

### 7.2 Make the build use the WPILib JDK

Run these in the same PowerShell window, from the `robot\2027-challenge` folder. This only affects this window.

```powershell
$env:JAVA_HOME = "C:\Users\Public\wpilib\2026\jdk"
Test-Path "$env:JAVA_HOME\bin\java.exe"
& "$env:JAVA_HOME\bin\java.exe" -version
```

**It worked if:** `Test-Path` prints `True`, and the version line says `17.0.` followed by a number of 14 or higher.

If `Test-Path` prints `False`, WPILib 2026 is not installed where expected. Go back to 1.1. UNVERIFIED: the folder name `jdk`; if your WPILib folder has a different JDK folder name, use that.

If you open a new PowerShell window later, run the `$env:JAVA_HOME = ...` line again.

### 7.3 Build

The first build downloads libraries, so the laptop needs internet (school Wi-Fi is fine). It can take several minutes.

```powershell
.\gradlew build
```

**It worked if:** the last lines include `BUILD SUCCESSFUL`.

**If it failed:**

- `PKIX path building failed`: you are not using the WPILib JDK. Redo 7.2 in this window. If it still fails, see 1.6 (try another internet connection).
- An error about git or `BuildConstants`: check `git --version` works in this window (1.5). The code's own comment says: if `BuildConstants` errors appear, clean and build again:

  ```powershell
  .\gradlew clean
  .\gradlew build
  ```

- Test failures: the build also runs the project's unit tests. Send the error text to whoever is writing the code. You can still try `.\gradlew deploy` (7.4); UNVERIFIED whether deploy runs the tests.

### 7.4 Deploy to the roboRIO

1. Robot powered on. Laptop connected by USB (Path A) or by Ethernet to the radio's DS port (Path B). You can keep school Wi-Fi on.
2. Run:

   ```powershell
   .\gradlew deploy
   ```

3. Gradle searches for the roboRIO for team 201, then copies the program. Do not turn the robot off while this runs.

**It worked if:** the output ends with `BUILD SUCCESSFUL`, and within about a minute the Driver Station's **Robot Code** light turns green (Section 8).

**If it failed:**

- It cannot find the roboRIO: check `http://172.22.11.2/` opens (USB) or `http://roboRIO-201-FRC.local/` opens. If not, go back to 3.3.
- The team number is wrong: the project reads team 201 from `.wpilib\wpilib_preferences.json`. It is already set to 201; do not change it.

**Alternative (VS Code), the same way the students will do it:** open the **2026 WPILib VS Code**, use File > Open Folder to open the project folder `feds-central\robot\2027-challenge` itself (as in the project README's "Running on the fixture"; the WPILib extension looks for the project at the root of the open folder, so do not open the repo root `feds-central`), press `Ctrl+Shift+P`, type `WPILib: Deploy Robot Code`, press Enter. A "Build Successful" message appears and the RioLog panel opens with the robot program's console output.

Git commands in the VS Code terminal still work from this folder, because it is inside the clone.

### 7.5 See the robot program's console output

In WPILib VS Code: `Ctrl+Shift+P`, type `WPILib: Start RioLog`, press Enter. Errors and stack traces from the robot program show here. The Driver Station's message area also shows errors.

### 7.6 Note about log files and a USB stick

The code writes log files to a USB stick plugged into the roboRIO (`/U/logs`). Plug the USB flash drive from "What to bring" into one of the roboRIO's USB-A ports before powering on. UNVERIFIED: whether the program runs cleanly without a stick. If RioLog shows errors mentioning `/U/`, that is the cause.

### 7.7 Verify once: students deploying from their own laptop

Students were told the shop laptop is where they deploy, and to ask you before trying anything else. Try this alternative once and write down whether it works:

1. Keep the shop laptop running the Driver Station, connected over Ethernet to the radio's DS port (Path B). Not on USB.
2. On a second laptop (yours or a student's) with WPILib 2026 installed and the branch checked out, plug the USB A-to-B cable into the roboRIO.
3. On the second laptop, run `WPILib: Deploy Robot Code` (or `.\gradlew deploy`).
4. Watch the shop laptop's Driver Station. Within about a minute **Robot Code** should go red during the deploy, then green.
5. Enable from the shop laptop and confirm the new code runs.

Result (write it down): works / does not work: `______________________________`

UNVERIFIED: I found no official source that says two laptops can be connected this way at the same time. If the Driver Station loses Communications, or the deploy cannot find the roboRIO, note it and tell students to use the shop laptop only.

---

## 8. Driver Station: connect, enable, disable, emergency stop

### 8.1 Set it up

1. Plug the Xbox controller into the laptop.
2. Start **FRC Driver Station**.
3. Click the **Setup** tab (gear icon) on the left.
4. In **Team Number**, type `201`. Press Enter or click outside the box.
5. Leave **Dashboard Type** as it is. You will open Elastic yourself (Section 9).

### 8.2 Check the three lights

1. Click the **Operation** tab.
2. Look at the status area. You want all three green:
   - **Communications**: the laptop is talking to the roboRIO.
   - **Robot Code**: the robot program is running.
   - **Joysticks**: at least one controller is detected.
3. The battery voltage should be shown.

**If Communications is red:**

1. Click the **Diagnostics** tab. Check **Enet Link** (cable plugged in, Path B) and **Robot** (roboRIO reachable).
2. Check the team number is 201 (8.1).
3. Path B: check the laptop's Ethernet is on automatic addressing (4.4).
4. Temporarily turn off the Windows firewall.
5. Try Path A (USB).

**If Robot Code is red** (Communications green): the program is not running or crashed. Redo the deploy (7.4) and open RioLog (7.5) to read the error.

### 8.3 Put the controller in slot 0

1. Click the **USB Devices** tab (the USB icon).
2. The Xbox controller should be in slot **0**. If it is in another slot, drag it to slot 0. Dragging also locks it there (locked devices are underlined).
3. Press buttons and move sticks. The bars in this tab should move.
4. If the controller is missing, press **F1** or click **Rescan**.

### 8.4 Enable, drive, disable

1. Make sure nobody is near the roller.
2. On the **Operation** tab, select **TeleOperated** mode.
3. Click **Enable**.
4. Use the controller. (Which buttons do what depends on the code. Ask whoever wrote it.)
5. Click **Disable**, or press **Enter**.

Robot status LEDs while enabled (Talon FX): **solid orange** = enabled with zero output; **blinking green** = driving forward; **blinking red** = driving in reverse.

### 8.5 Emergency stop

1. Press the **Space bar**. This works even if the Driver Station window is not focused. The robot stops immediately.
2. After an E-stop, the robot will not enable again until the roboRIO is rebooted.
3. To reboot: **Diagnostics** tab, click **Reboot roboRIO**, confirm. Or turn the main breaker off and on.

Keyboard summary:

| Key | Effect |
|---|---|
| Enter | Disable |
| Space | Emergency stop (needs roboRIO reboot afterward) |
| `[` + `]` + `\` pressed together | Enable |
| F1 | Rescan joysticks |

---

## 9. Dashboard (Elastic): confirm data from the robot

1. Keep the Driver Station open and connected (Communications green).
2. Open the WPILib VS Code. Press `Ctrl+Shift+P`, type `WPILib: Start Tool`, press Enter, choose **Elastic**.
3. In Elastic, click the settings gear at the top.
4. In the IP address dropdown, choose **Driver Station**. (Elastic then gets the robot's address from the Driver Station.)
   - If that does not connect, choose **Custom** and type `172.22.11.2` (Path A) or `10.2.1.2` (Path B).
5. Close settings.
6. **It worked if:** the bottom of the window shows green text `Network Tables: Connected (<address>)`. Red `Network Tables: Disconnected` means it is not connected.
7. To see data: click the **+** button labeled **Add Widget** in the top bar. A tree of topics opens. Expand tables by clicking their names. Drag a topic onto the grid to show its value.
8. A good first check: the code publishes build metadata. Look for a table named `AdvantageKit` and inside it the git commit (`GitSHA`). UNVERIFIED: the exact path (it may be under `AdvantageKit/RealMetadata`). Compare the value with `git log -1` on the laptop. If they match, the robot is running the code you just deployed.

---

## 10. Leave the shop laptop ready for students

The shop laptop is THE station for the fixture all week. It stays at the fixture, and every student group deploys and drives from it, following "Running on the fixture" in `robot/2027-challenge/README.md`:

1. Push their branch from their own laptop.
2. On the shop laptop, open the `feds-central\robot\2027-challenge` folder in 2026 WPILib VS Code.
3. In its terminal: `git fetch`, `git checkout bot-challenge-X`, `git pull`.
4. `Ctrl+Shift+P`, `WPILib: Deploy Robot Code`.
5. FRC Driver Station, wait for Communications and Robot Code to go green, enable.

They are told not to edit code on the shop laptop. Before you leave, make sure every one of those steps works for them. Do this last, after everything else in the evening.

### 10.1 The clone

- [ ] There is exactly one `feds-central` clone on the shop laptop, and you wrote its path in 7.1: `______________________________`
- [ ] If there was none, you made one in 7.1 (`git clone https://github.com/feds201/feds-central.git` in your user folder).
- [ ] Leave a shortcut to that folder on the desktop, or write the path on a note taped to the fixture, so students can find it.

### 10.2 WPILib VS Code opens it and can deploy

1. Open the **2026 WPILib VS Code** (not a regular VS Code).
2. File > Open Folder, pick the project folder `feds-central\robot\2027-challenge` (not the repo root `feds-central`).
3. Press `Ctrl+Shift+P`, type `WPILib: Deploy Robot Code`, press Enter.
4. **It worked if:** it says the build was successful and the Driver Station's Robot Code light goes green.
5. If it says no WPILib project was found, or the WPILib commands are missing, check that the open folder is `robot\2027-challenge` (the VS Code Explorer should show `build.gradle` and a `.wpilib` folder at the top level). Fix it and try again.
6. Leave VS Code open on that folder.

### 10.3 `git fetch` works without a password prompt

The repo `feds201/feds-central` on GitHub is public, so reading it over HTTPS needs no login.

1. In the VS Code terminal (View > Terminal), which opens in `feds-central\robot\2027-challenge` (inside the clone, so git works there), run:

   ```powershell
   git remote -v
   ```

   It should show `https://github.com/feds201/feds-central.git` for `origin`.

2. Run:

   ```powershell
   git fetch
   ```

3. **It worked if:** it finishes with no window or prompt asking you to sign in.
4. If it asks for a username, password, or GitHub sign-in: cancel it. Then point `origin` at the public HTTPS address and try again:

   ```powershell
   git remote set-url origin https://github.com/feds201/feds-central.git
   git fetch
   ```

   (An address starting with `git@github.com:` uses SSH keys, which need a key set up on this laptop. The HTTPS address does not.)
5. Do not sign in with your own GitHub account to make this work. Students only fetch and pull; they never push from this laptop. If you choose to sign in anyway, know that anyone at the laptop could then push as you.

### 10.4 The working tree is clean and on a known branch

1. In the VS Code terminal, run:

   ```powershell
   git status
   ```

2. You want: `nothing to commit, working tree clean`. If students see changed files left behind, `git checkout` of their branch can fail (the README warns them about this).
3. If it lists changed or untracked files, put them aside without deleting them:

   ```powershell
   git stash push --include-untracked -m "left on shop laptop"
   git status
   ```

   (Students' own work is on their laptops and on GitHub, so a stash here is only a safety copy. `git stash list` shows what is saved.)
4. Put the laptop on a known branch and bring it up to date. This guide uses `bot-challenge-reference`, which you just verified on the fixture:

   ```powershell
   git checkout bot-challenge-reference
   git pull
   git status
   ```

5. **It worked if:** `git status` says `On branch bot-challenge-reference`, `Your branch is up to date`, and `nothing to commit, working tree clean`.
6. Show students how to get back here if they get stuck: run `git status`, then the same `git checkout bot-challenge-reference` and `git pull`.

### 10.5 Hardware that stays at the fixture

- [ ] The **USB stick stays in the roboRIO**. The code writes its logs there (7.6), and the README tells students to leave it in.
- [ ] The **USB A-to-B cable stays at the fixture**, plugged into the roboRIO, so the shop laptop can always reach it (Path A).
- [ ] The Ethernet cable to the radio's DS port (if you use Path B) stays at the fixture.
- [ ] The Xbox controller stays at the fixture, and in the Driver Station's USB Devices tab it is locked in slot **0** (8.3).
- [ ] The Driver Station team number is `201` (8.1).

### 10.6 Facts students will need

Write these on a note at the fixture, or give them to whoever owns the students' doc:

- [ ] **Motor CAN ID:** `______` (from 5.4). All seven motors use this same ID; students are asked to find it as part of getting to know the hardware.
- [ ] **Motor model on the fixture right now:** Falcon 500 / Kraken X60 (from 5.2).
- [ ] **Clone path:** (from 10.1).
- [ ] **Result of 7.7** (deploying from their own laptop): works / does not work. Students were told to ask you first.

---

## 11. Tuning the end effector

To be filled in once the code is finished.

## 12. Final verification run

To be filled in once the code is finished.

---

## 13. Sources

WPILib

- WPILib installation: https://docs.wpilib.org/en/stable/docs/zero-to-robot/step-2/wpilib-setup.html
- WPILib releases (download): https://github.com/wpilibsuite/allwpilib/releases/latest/
- FRC Game Tools installation: https://docs.wpilib.org/en/stable/docs/zero-to-robot/step-2/frc-game-tools.html
- roboRIO imaging, USB connection and troubleshooting (written for roboRIO 1; used here only for the USB cable, the not-found checklist, and the Imaging Tool): https://docs.wpilib.org/en/stable/docs/zero-to-robot/step-3/imaging-your-roborio.html
- Imaging a roboRIO 2 (microSD card, 2 GB or more, card reader): https://docs.wpilib.org/en/stable/docs/zero-to-robot/step-3/roborio2-imaging.html
- roboRIO web dashboard: https://docs.wpilib.org/en/stable/docs/software/roborio-info/roborio-web-dashboard.html
- Radio programming (VH-109): https://docs.wpilib.org/en/stable/docs/zero-to-robot/step-3/radio-programming.html
- IP configurations: https://docs.wpilib.org/en/stable/docs/networking/networking-introduction/ip-configurations.html
- Robot wiring (2026): https://docs.wpilib.org/en/stable/docs/zero-to-robot/step-1/intro-to-frc-robot-wiring.html
- CAN wiring basics: https://docs.wpilib.org/en/stable/docs/hardware/hardware-basics/can-wiring-basics.html
- Hardware component overview: https://docs.wpilib.org/en/stable/docs/controls-overviews/control-system-hardware.html
- Building and deploying in VS Code: https://docs.wpilib.org/en/stable/docs/software/vscode-overview/deploying-robot-code.html
- Gradle tasks: https://docs.wpilib.org/en/stable/docs/software/advanced-gradlerio/gradlew-tasks.html
- GradleRIO README: https://github.com/wpilibsuite/GradleRIO
- Running a test program / Driver Station checks: https://docs.wpilib.org/en/stable/docs/zero-to-robot/step-4/running-test-program.html
- Driver Station: https://docs.wpilib.org/en/stable/docs/software/driverstation/driver-station.html
- Elastic in WPILib: https://docs.wpilib.org/en/stable/docs/software/dashboards/elastic.html
- AprilTag introduction: https://docs.wpilib.org/en/stable/docs/software/vision-processing/apriltag/apriltag-intro.html

NI / FIRST

- FRC Game Tools download: https://www.ni.com/en/support/downloads/drivers/download.frc-game-tools.html
- 2026 AprilTag Images and User Guide: https://firstfrc.blob.core.windows.net/frc2026/FieldAssets/2026-apriltag-images-user-guide.pdf
- FRC playing field resources: https://www.firstinspires.org/resources/library/frc/playing-field

CTRE

- Phoenix Tuner X: https://v6.docs.ctr-electronics.com/en/stable/docs/tuner/index.html
- Tuner X in the Microsoft Store: https://apps.microsoft.com/detail/9NVV4PWDW27Z
- Connecting Tuner X: https://v6.docs.ctr-electronics.com/en/stable/docs/tuner/connecting.html
- Device list (card colors, field upgrade): https://v6.docs.ctr-electronics.com/en/stable/docs/tuner/device-list.html
- Device details (ID, Set, Blink): https://v6.docs.ctr-electronics.com/en/stable/docs/tuner/device-details-page.html
- Controlling devices from Tuner X: https://v6.docs.ctr-electronics.com/en/stable/docs/tuner/controlling-devices.html
- Talon FX status LEDs: https://v6.docs.ctr-electronics.com/en/stable/docs/hardware-reference/talonfx/index.html
- Bring Up: CAN Bus (Phoenix 5-era docs; default device ID 0, start your IDs at 1): https://v5.docs.ctr-electronics.com/en/stable/ch08_BringUpCAN.html
- New for 2026 (firmware and API): https://v6.docs.ctr-electronics.com/en/stable/docs/yearly-changes/yearly-changelog.html
- PDP product page (10A roboRIO output, 20A VRM/PCM output, CAN termination): https://store.ctr-electronics.com/power-distribution-panel

Vivid-Hosting (VH-109 radio)

- Documentation home: https://frc-radio.vivid-hosting.net/
- Quick start: https://frc-radio.vivid-hosting.net/overview/quick-start-guide.md
- Programming your radio at home: https://frc-radio.vivid-hosting.net/overview/programming-your-radio-at-home.md
- Network Assistant tool: https://frc-radio.vivid-hosting.net/overview/programming-your-radio-at-home/network-assistant-tool.md
- Practicing at home: https://frc-radio.vivid-hosting.net/overview/practicing-at-home.md
- Ports: https://frc-radio.vivid-hosting.net/tech-specs/ports.md
- LED status: https://frc-radio.vivid-hosting.net/overview/led-status-indications.md
- Firmware releases: https://frc-radio.vivid-hosting.net/overview/firmware-releases.md

Limelight

- Limelight 4 quick start: https://docs.limelightvision.io/docs/docs-limelight/getting-started/limelight-4
- Limelight 3G quick start: https://docs.limelightvision.io/docs/docs-limelight/getting-started/limelight-3g
- Limelight 3 quick start: https://docs.limelightvision.io/docs/docs-limelight/getting-started/limelight-3
- Limelight 2/2+ quick start: https://docs.limelightvision.io/docs/docs-limelight/getting-started/limelight-2
- Pipelines: https://docs.limelightvision.io/docs/docs-limelight/getting-started/pipelines
- AprilTag pipelines: https://docs.limelightvision.io/docs/docs-limelight/pipeline-apriltag/apriltags
- 3D AprilTags: https://docs.limelightvision.io/docs/docs-limelight/pipeline-apriltag/apriltag-3d
- Downloads (Hardware Manager, OS images): https://docs.limelightvision.io/docs/resources/downloads

Elastic

- Connecting to your robot: https://frc-elastic.gitbook.io/docs/getting-started/connecting-to-your-robot.md
- Adding widgets: https://frc-elastic.gitbook.io/docs/customizing-your-dashboard/adding-and-customizing-widgets.md

Third-party (used only where marked UNVERIFIED)

- Team 930 Limelight AprilTag setup (Full 3D Targeting location): https://sites.google.com/view/team930programmingdoc/cameras/limelight/limelight-april-tag-competition-setup
- PhotonVision networking (VH-109 DS port tether): https://docs.photonvision.org/en/latest/docs/quick-start/networking.html
- Git for Windows: https://git-scm.com/download/win
- balenaEtcher: https://etcher.balena.io/
