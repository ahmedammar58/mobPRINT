package dev.jenil.capt

/**
 * Thrown out of [Lbp2900Job.print] when the caller's cancellation check
 * returns true. The job has already made its best effort to tell the printer
 * to cancel before this reaches the caller.
 */
class PrintCancelledException : Exception("printing cancelled")
