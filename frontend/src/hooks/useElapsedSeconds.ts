import { useEffect, useState } from 'react'

/** Whole seconds since the calling component mounted. */
export function useElapsedSeconds(): number {
  const [seconds, setSeconds] = useState(0)

  useEffect(() => {
    // Measured from the clock: background tabs throttle intervals.
    const start = Date.now()
    const timer = setInterval(
      () => setSeconds(Math.floor((Date.now() - start) / 1000)),
      1000,
    )
    return () => clearInterval(timer)
  }, [])

  return seconds
}
