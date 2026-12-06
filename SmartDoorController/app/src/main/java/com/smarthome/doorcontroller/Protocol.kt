package com.smarthome.doorcontroller

/**
 * The serial protocol shared with the Arduino sketch (9600 baud, newline-terminated lines).
 *
 *   App -> Arduino      U2580       unlock
 *                       L2580       lock
 *                       C2580,7391  change PIN (old,new)
 *
 *   Arduino -> App      DOOR UNLOCKED | DOOR LOCKED | WRONG PIN | WRONG OLD PIN |
 *                       PIN CHANGED SUCCESSFULLY | SMART DOOR READY
 */
object Protocol {
    const val PIN_LENGTH = 4
    const val AUTO_LOCK_SECONDS = 30

    const val R_UNLOCKED = "DOOR UNLOCKED"
    const val R_LOCKED = "DOOR LOCKED"
    const val R_WRONG_PIN = "WRONG PIN"
    const val R_WRONG_OLD_PIN = "WRONG OLD PIN"
    const val R_PIN_CHANGED = "PIN CHANGED SUCCESSFULLY"
    const val R_READY = "SMART DOOR READY"

    fun isValidPin(pin: String): Boolean =
        pin.length == PIN_LENGTH && pin.all { it in '0'..'9' }

    // The builders refuse to produce a malformed command, so one can never be sent by accident.
    fun unlock(pin: String): String {
        require(isValidPin(pin)) { "Invalid PIN" }
        return "U$pin"
    }

    fun lock(pin: String): String {
        require(isValidPin(pin)) { "Invalid PIN" }
        return "L$pin"
    }

    fun changePin(oldPin: String, newPin: String): String {
        require(isValidPin(oldPin) && isValidPin(newPin)) { "Invalid PIN" }
        return "C$oldPin,$newPin"
    }
}
