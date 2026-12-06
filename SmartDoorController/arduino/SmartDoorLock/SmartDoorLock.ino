/*
  SMART HOME - Smart Door Controller  (Arduino Uno + HC-05 + 4x4 keypad + servo lock)

  Talks to the "SMART HOME" Android app over Bluetooth Classic (SPP) at 9600 baud.
  All messages are one line, ended with a newline.

  App -> Arduino            Arduino -> App
  --------------            -----------------------------
  U2580       unlock        DOOR UNLOCKED
  L2580       lock          DOOR LOCKED
  C2580,7391  change PIN    WRONG PIN
                            WRONG OLD PIN
                            PIN CHANGED SUCCESSFULLY
                            SMART DOOR READY   (sent once at power-up)

  - Default PIN is 2580. A changed PIN is saved in EEPROM and survives power loss.
  - The PIN is the same for the phone and for the physical keypad.
  - The door locks itself 30 seconds after every unlock. This timer runs HERE, not on the phone.

  Keypad: type the 4-digit PIN, then press # to lock/unlock. Press * to clear what you typed.

  Library to install (Arduino IDE > Tools > Manage Libraries):  "Keypad" by Mark Stanley, Alexander Brevig
  (SoftwareSerial, Servo and EEPROM are built in.)

  Wiring
    HC-05  VCC -> 5V          HC-05 GND -> GND
    HC-05  TXD -> Arduino D2
    HC-05  RXD <- Arduino D3  through a voltage divider (1k from D3 to RXD, 2k from RXD to GND)
    Servo  signal -> D10, servo power -> 5V (use an external 5V supply if the servo twitches), GND common
    Keypad rows -> D4 D5 D6 D7      Keypad columns -> D8 D9 D11 D12
*/

#include <SoftwareSerial.h>
#include <Servo.h>
#include <EEPROM.h>
#include <Keypad.h>

// ------------------------------------------------------------------ settings
const byte BT_RX_PIN = 2;            // Arduino receives here  (HC-05 TXD)
const byte BT_TX_PIN = 3;            // Arduino sends from here (HC-05 RXD, via divider)
const byte SERVO_PIN = 10;

const int LOCKED_ANGLE   = 0;        // adjust to match your model's lock position
const int UNLOCKED_ANGLE = 90;       // adjust to match your model's open position

const unsigned long AUTO_LOCK_MS    = 30000UL;   // 30 seconds
const unsigned long ENTRY_TIMEOUT_MS = 10000UL;  // clear a half-typed keypad PIN after 10 s

const byte PIN_LEN = 4;
const char DEFAULT_PIN[PIN_LEN + 1] = "2580";

const int  EEPROM_MAGIC_ADDR = 0;    // 1 byte marker: "the PIN stored below is valid"
const int  EEPROM_PIN_ADDR   = 1;    // 4 bytes of PIN characters
const byte EEPROM_MAGIC      = 0xA5;

// ------------------------------------------------------------------- keypad
const byte ROWS = 4;
const byte COLS = 4;                 // using a 4x3 keypad? set COLS to 3 and remove the 4th column pin/key
char keys[ROWS][COLS] = {
  {'1', '2', '3', 'A'},
  {'4', '5', '6', 'B'},
  {'7', '8', '9', 'C'},
  {'*', '0', '#', 'D'}
};
byte rowPins[ROWS] = {4, 5, 6, 7};
byte colPins[COLS] = {8, 9, 11, 12};
Keypad keypad = Keypad(makeKeymap(keys), rowPins, colPins, ROWS, COLS);

// ------------------------------------------------------------------- state
SoftwareSerial bt(BT_RX_PIN, BT_TX_PIN);
Servo lockServo;

char currentPin[PIN_LEN + 1];
bool doorUnlocked = false;
unsigned long unlockedAt = 0;

char rxBuf[24];
byte rxLen = 0;
bool rxOverflow = false;

char entry[PIN_LEN + 1];
byte entryLen = 0;
unsigned long lastKeyAt = 0;

// ------------------------------------------------------------------ helpers
void reply(const char *message) {
  bt.println(message);               // "\r\n" ending; the app trims the \r
}

bool isDigits(const char *s, byte count) {
  for (byte i = 0; i < count; i++) {
    if (s[i] < '0' || s[i] > '9') return false;
  }
  return true;
}

bool pinMatches(const char *candidate) {
  return strncmp(candidate, currentPin, PIN_LEN) == 0;
}

void savePin(const char *pin) {
  for (byte i = 0; i < PIN_LEN; i++) {
    EEPROM.update(EEPROM_PIN_ADDR + i, pin[i]);
  }
  EEPROM.update(EEPROM_MAGIC_ADDR, EEPROM_MAGIC);   // marker last, so a power cut can't leave a half-written PIN marked valid
  memcpy(currentPin, pin, PIN_LEN);
  currentPin[PIN_LEN] = '\0';
}

void loadPin() {
  bool valid = (EEPROM.read(EEPROM_MAGIC_ADDR) == EEPROM_MAGIC);
  if (valid) {
    for (byte i = 0; i < PIN_LEN; i++) {
      currentPin[i] = (char)EEPROM.read(EEPROM_PIN_ADDR + i);
    }
    currentPin[PIN_LEN] = '\0';
    valid = isDigits(currentPin, PIN_LEN);
  }
  if (!valid) {
    savePin(DEFAULT_PIN);            // first run (or corrupted memory): use 2580
  }
}

// Attach only while moving: stops servo jitter and keeps SoftwareSerial reliable.
void moveServo(int angle) {
  lockServo.attach(SERVO_PIN);
  lockServo.write(angle);
  delay(600);
  lockServo.detach();
}

void unlockDoor() {
  moveServo(UNLOCKED_ANGLE);
  doorUnlocked = true;
  unlockedAt = millis();
  digitalWrite(LED_BUILTIN, HIGH);
  reply("DOOR UNLOCKED");
}

void lockDoor() {
  moveServo(LOCKED_ANGLE);
  doorUnlocked = false;
  digitalWrite(LED_BUILTIN, LOW);
  reply("DOOR LOCKED");
}

// ---------------------------------------------------------------- Bluetooth
void handleCommand(const char *line) {
  size_t len = strlen(line);

  // U2580 / L2580
  if (len == 1 + PIN_LEN && (line[0] == 'U' || line[0] == 'L') && isDigits(line + 1, PIN_LEN)) {
    if (!pinMatches(line + 1)) {
      reply("WRONG PIN");
    } else if (line[0] == 'U') {
      unlockDoor();
    } else {
      lockDoor();
    }
    return;
  }

  // C2580,7391
  if (len == 2 * PIN_LEN + 2 && line[0] == 'C' && line[1 + PIN_LEN] == ',' &&
      isDigits(line + 1, PIN_LEN) && isDigits(line + 2 + PIN_LEN, PIN_LEN)) {
    if (!pinMatches(line + 1)) {
      reply("WRONG OLD PIN");
    } else {
      savePin(line + 2 + PIN_LEN);
      reply("PIN CHANGED SUCCESSFULLY");
    }
    return;
  }
  // anything else is ignored
}

void handleBluetooth() {
  while (bt.available()) {
    char c = (char)bt.read();
    if (c == '\r') continue;
    if (c == '\n') {
      rxBuf[rxLen] = '\0';
      if (!rxOverflow && rxLen > 0) handleCommand(rxBuf);
      rxLen = 0;
      rxOverflow = false;
    } else if (rxLen < sizeof(rxBuf) - 1) {
      rxBuf[rxLen++] = c;
    } else {
      rxOverflow = true;             // line too long: discard it when the newline arrives
    }
  }
}

// ------------------------------------------------------------------- keypad
void clearEntry() {
  entryLen = 0;
  entry[0] = '\0';
}

void handleKeypad() {
  if (entryLen > 0 && millis() - lastKeyAt > ENTRY_TIMEOUT_MS) clearEntry();

  char key = keypad.getKey();
  if (!key) return;
  lastKeyAt = millis();

  if (key >= '0' && key <= '9') {
    if (entryLen < PIN_LEN) {
      entry[entryLen++] = key;
      entry[entryLen] = '\0';
    }
  } else if (key == '*') {
    clearEntry();
  } else if (key == '#') {
    if (entryLen == PIN_LEN && pinMatches(entry)) {
      if (doorUnlocked) lockDoor(); else unlockDoor();
    } else {
      reply("WRONG PIN");            // the app shows a warning if someone fails at the door
    }
    clearEntry();
  }
}

// -------------------------------------------------------------------- main
void setup() {
  pinMode(LED_BUILTIN, OUTPUT);
  bt.begin(9600);                    // HC-05 default data baud rate
  loadPin();
  clearEntry();

  moveServo(LOCKED_ANGLE);           // always start locked
  doorUnlocked = false;
  reply("SMART DOOR READY");
}

void loop() {
  handleBluetooth();
  handleKeypad();

  // The Arduino, not the phone, decides when the door re-locks.
  if (doorUnlocked && millis() - unlockedAt >= AUTO_LOCK_MS) {
    lockDoor();
  }
}
