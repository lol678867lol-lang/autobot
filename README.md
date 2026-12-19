# AutoBot

Fabric-Client-Mod für **Minecraft 1.21.11** mit Automatisierungs-Menü, aufbauend auf [Baritone](https://github.com/cabaletta/baritone).

> ⚠️ Automatisierung ist auf vielen Servern verboten. Nutze die Mod nur in Einzelspieler-Welten oder wo es ausdrücklich erlaubt ist.

## Funktionen
- **Schematic bauen** (`.litematic`, `.schem`, `.nbt` aus `.minecraft/schematics`), Ursprung per Buttons oder Stick verschieben
- **Autominer**: Diamant, Netherite, Eisen, Gold, Kupfer, Kohle, Redstone, Lapis, Smaragd, Quarz, mit Anzahl
- **Autodigout** (Bereich markieren), **Autotree** (Baumart wählen), **Blockfarm** (beliebigen Block suchen)
- **Basefinder** / **Structurefinder** (erkunden und scannen, stoppen bei Fund)
- **Mobkill** mit Anzahl, **Warteschlange** zum Verketten von Aufgaben
- Passendes Werkzeug pro Block (Schaufel, Axt, Spitzhacke), Haltbarkeits-Schutz bei ca. 5 %
- **Auto-Logout** bei Lebensgefahr ohne Totem

## Tasten
| Taste | Aktion |
|---|---|
| Rechte Shift | Menü öffnen |
| G | Block markieren (Pos1/Pos2; mit Stick in der Hand: Schematic-Ursprung) |
| K | Alles stoppen |

## Installation
1. [Fabric Loader](https://fabricmc.net/use/) 0.18.4+ und [Fabric API](https://modrinth.com/mod/fabric-api) für 1.21.11 installieren.
2. `baritone-api-fabric-1.17.0.jar` (offizielle Baritone-Releases, nicht "standalone") in `mods/` legen.
3. `autobot-*.jar` aus den [Releases](../../releases) ebenfalls in `mods/` legen.

## Selbst bauen
Voraussetzungen: JDK 21, Gradle 8.14+.

```bash
# Baritone-API in libs/ ablegen (wird nicht mit eingecheckt)
cp baritone-api-fabric-1.17.0.jar libs/
gradle build
```
Die Mod liegt danach in `build/libs/`.

## GitHub Actions
Der Workflow `.github/workflows/build.yml` baut bei jedem Push und lädt die Baritone-API-Jar automatisch. Optional kannst du unter *Settings → Secrets and variables → Actions → Variables* die Variable `BARITONE_JAR_URL` (direkter Download-Link) setzen, dann wird diese Quelle zuerst benutzt. Ein Tag wie `v0.1.0` erzeugt automatisch ein Release mit der Jar.

## Noch nicht enthalten
- Items aus Shulkerboxen entnehmen
- Automatisches Craften fehlender Materialien
- Schematic-Vorschau im Spiel

## Lizenz
MIT, siehe [LICENSE](LICENSE). Baritone steht unter LGPL-3.0 und gehört nicht zu diesem Repository.
