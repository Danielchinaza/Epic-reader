package com.example.data.parser

sealed class BookParseException(message: String) : Exception(message) {
    class UnsupportedFormat(ext: String) :
        BookParseException("Unsupported file type ($ext). EpicReader supports EPUB, PDF, and TXT ebooks.")

    class DrmProtected(details: String) :
        BookParseException(details)

    class EmptyOrCorrupt(details: String) :
        BookParseException(details)
}
