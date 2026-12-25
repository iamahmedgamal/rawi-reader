import com.iamahmedgamal.reader.player.GeneratedAudioFiles
import java.io.File
fun main() {
    val root = java.nio.file.Files.createTempDirectory("readvoxa-audio-cache").toFile()
    try {
        fun clip(id: String, name: String, time: Long): File {
            val file = File(GeneratedAudioFiles.book(root,id), "$name.wav")
            file.parentFile.mkdirs()
            file.writeBytes(ByteArray(10))
            File(file.parentFile,file.name+".timings.json").writeText("abc")
            file.setLastModified(time)
            return file
        }
        val other = File(root,"original-book.pdf").apply { writeText("not derived audio") }
        val first = clip("book1","old",1000)
        val second = clip("book2","next",2000)
        val keep = clip("book1","now",3000)
        GeneratedAudioFiles.prune(root, keep, 26)
        check(!first.exists() && !File(first.parentFile,first.name+".timings.json").exists())
        check(second.exists() && keep.exists() && other.exists())
        GeneratedAudioFiles.deleteBook(root,"book1")
        check(!keep.exists() && second.exists() && other.exists())
        check(runCatching { GeneratedAudioFiles.book(root,"../escape") }.isFailure)
        println("4 checks, 0 failed")
    } finally { root.deleteRecursively() }
}
