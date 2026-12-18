# Патчи Player Relay (вложенный мод)

Исходники: https://github.com/HintSystem/Player-Relay (клон в /tmp/player-relay, стирается при сбросе песочницы — переклонируй).

При пересборке вложенного jar нужно заново применить:

## 1. ElinotpohueBridge.java
Скопировать `ElinotpohueBridge.java` из этой папки в
`src/main/java/dev/hintsystem/playerrelay/` (mojmap-имена; в 1.21.11 mojmap метод RegistryKey — `identifier()`).
Он нужен нашему `RelayBridge` (опрос инвентарей для хаба).

## 2. Фикс краша PaperDollRenderer
В `PaperDollRenderer.tick(...)` обернуть тик манекена:

```java
if (livingEntity.isAlive()) {
    try {
        livingEntity.tick();
    } catch (NullPointerException e) {
        // A seated fake player reports isPassenger() but has no vehicle;
        // vanilla Entity.baseTick dereferences getVehicle() unconditionally.
    }
    livingEntity.tickCount++;
}
```
Причина: поза SITTING → FakePlayer.isPassenger()==true, ванильный `Entity.baseTick` (1.21.11) зовёт
`getVehicle().isRemoved()` без проверки → NPE.

## Сборка и вставка
```bash
cd /tmp/player-relay && chmod +x gradlew && ./gradlew -q build --no-daemon
# патч modmenu-parent внутрь jar:
unzip -q build/libs/playerrelay-1.5.1+1.21.11.jar fabric.mod.json -d /tmp/rj && cd /tmp/rj
# добавить в fabric.mod.json: "custom": {"modmenu": {"parent": "elinotpohue"}}
zip -q /tmp/player-relay/build/libs/playerrelay-1.5.1+1.21.11.jar fabric.mod.json
cp /tmp/player-relay/build/libs/playerrelay-1.5.1+1.21.11.jar <repo>/src/main/resources/META-INF/jars/
```
Требования окружения: Gradle 9.5.1 (свой wrapper), JDK21. Наш build.gradle использует
`modCompileOnly files("src/main/resources/META-INF/jars/playerrelay-1.5.1+1.21.11.jar")` — loom ≥1.17
обязателен (их jar содержит маркер Loom 1.17.21).
