import com.iamahmedgamal.reader.player.SupertonicPack
import java.io.File
fun main(args: Array<String>) {
    val archive = File(args[0])
    val root = java.nio.file.Files.createTempDirectory("rawi-pack-check").toFile()
    try {
        check(SupertonicPack.verifyArchive(archive))
        val installed = SupertonicPack.install(archive, root)
        check(SupertonicPack.installed(installed, deep = true))
        check(SupertonicPack.install(archive, root) == installed)
        File(installed, "voice.bin").writeBytes(byteArrayOf(1))
        check(!SupertonicPack.installed(installed, deep = true))
        check(SupertonicPack.installed(SupertonicPack.install(archive, root), deep = true))
        val fake = File(root, "fake.tar.bz2").apply { writeText("truncated") }
        check(runCatching { SupertonicPack.install(fake, root) }.isFailure)
        println("6 checks, 0 failed")
    } finally { root.deleteRecursively() }
}
