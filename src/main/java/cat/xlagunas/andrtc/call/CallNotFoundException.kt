package cat.xlagunas.andrtc.call

/** The call does not exist or the user was not invited; callers cannot tell which. */
class CallNotFoundException : RuntimeException("Call not found")
