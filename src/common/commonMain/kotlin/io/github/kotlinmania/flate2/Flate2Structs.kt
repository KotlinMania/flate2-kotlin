package io.github.kotlinmania.flate2

/**
 * When compressing data, the compression level can be specified by a value in
 * this struct.
 */
public open class Compression(
    public var value: UInt,
) {
    public var field0: UInt
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): Compression = Compression(value)

    /**
     * Returns an integer representing the compression level, typically on a
     * scale of 0-9. See [`new`](Self.new) for details about compression levels.
     */
    public open fun level(): UInt = this.value

    public companion object {
        /**
         * Creates a new description of the compression level with an explicitly
         * specified integer.
         *
         * The integer here is typically on a scale of 0-9 where 0 means "no
         * compression" and 9 means "take as long as you'd like".
         */
        public fun new(level: UInt): Compression = Compression(level)

        /**
         * No compression is to be performed, this may actually inflate data
         * slightly when encoding.
         */
        public fun none(): Compression = Compression(0u)

        /**
         * Optimize for the best speed of encoding.
         */
        public fun fast(): Compression = Compression(1u)

        /**
         * Optimize for the size of data being encoded.
         */
        public fun best(): Compression = Compression(9u)

        public fun default(): Compression = Compression(6u)
    }
}
