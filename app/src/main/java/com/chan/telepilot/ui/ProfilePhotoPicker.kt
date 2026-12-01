package com.chan.telepilot.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.chan.telepilot.diagnostics.CrashLogger
import com.chan.telepilot.tdlib.ChatRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 换头像共用流程（0.2.22，个人资料页 + 账号页共用）。
 *
 * 背景：0.2.20 的换头像在真机上两个入口点了都没反应、没有任何提示——
 * 选图、拷贝、发 SetProfilePhoto 哪一步死了都看不出来。这一版把整条路
 * 改成“失败必吭声”：try/catch 包住整个协程（finally 里复位上传状态，
 * 异常再也不能悄悄杀掉协程）、每个结果都 Toast + 记诊断日志
 * （CrashLogger.log，设置页“诊断日志”能看到）。
 *
 * 另外两个 0.2.20 的坑一起堵：
 * - 假成功：sendAwait 30 秒没回包回 null，原来被当成成功误报“头像已更新”。
 *   现在 ChatRepository.setMyProfilePhoto 里 null 明确按失败算。
 * - 假刷新：成功后只 reload 不核对，服务端/缓存还没换就报已更新。
 *   现在重取 GetMe 比对头像 fileId（最多等 3 次、每次隔 1.5 秒），
 *   真变了才报“头像已更新”，没变就如实说“服务器还没更新头像”。
 */
class ProfilePhotoPicker(
    val uploading: Boolean,
    val launch: () -> Unit,
)

@Composable
fun rememberProfilePhotoPicker(
    repository: ChatRepository?,
    onPhotoUpdated: () -> Unit,
): ProfilePhotoPicker {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var uploadingPhoto by remember { mutableStateOf(false) }

    fun toast(msg: String, long: Boolean = false) {
        Toast.makeText(
            context,
            msg,
            if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT,
        ).show()
    }

    fun log(msg: String) {
        CrashLogger.log("avatar $msg")
    }

    val pickPhoto = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri == null) {
            log("pick cancelled")
            toast("已取消，没选照片")
            return@rememberLauncherForActivityResult
        }
        val repo = repository
        if (repo == null) {
            log("pick failed: repository null")
            toast("换头像暂不可用，请重进再试", true)
            return@rememberLauncherForActivityResult
        }
        uploadingPhoto = true
        scope.launch {
            try {
                log("pick uri=$uri")
                val oldId = try {
                    repo.loadMe()?.avatarFileId ?: 0
                } catch (e: Exception) {
                    log("loadMe before failed: ${e::class.simpleName}: ${e.message}")
                    0
                }
                val file = withContext(Dispatchers.IO) {
                    try {
                        // 0.2.23：每次选图写唯一文件名，并清掉旧文件（含 0.2.22
                        // 的固定名 profile_photo.jpg），断掉“同一路径复用”的疑问。
                        context.filesDir.listFiles { f ->
                            f.name.startsWith("profile_photo_") && f.name.endsWith(".jpg")
                        }?.forEach { it.delete() }
                        File(context.filesDir, "profile_photo.jpg").delete()
                        val target = File(
                            context.filesDir,
                            "profile_photo_${System.currentTimeMillis()}.jpg",
                        )
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            target.outputStream().use { output -> input.copyTo(output) }
                        }
                        if (target.exists() && target.length() > 0) target else null
                    } catch (e: Exception) {
                        log("copy failed: ${e::class.simpleName}: ${e.message}")
                        null
                    }
                }
                if (file == null) {
                    log("copy failed: empty file")
                    toast("读取图片失败，请换一张图试试", true)
                    return@launch
                }
                log("upload file=${file.length()} bytes oldAvatarId=$oldId")
                val error = repo.setMyProfilePhoto(file.absolutePath)
                if (error != null) {
                    log("set failed: $error")
                    toast("设置头像失败：$error", true)
                    return@launch
                }
                // 成功回包后强制刷新并核对：重取 GetMe，比头像 fileId 真变了没有。
                // 服务端/本地缓存可能慢半拍，最多等 3 次、每次隔 1.5 秒。
                var newId = 0
                for (attempt in 0 until 3) {
                    newId = try {
                        repo.loadMe()?.avatarFileId ?: 0
                    } catch (e: Exception) {
                        log("loadMe after failed: ${e::class.simpleName}: ${e.message}")
                        0
                    }
                    if (newId != 0 && newId != oldId) break
                    if (attempt < 2) delay(1500)
                }
                log("verify oldAvatarId=$oldId newAvatarId=$newId")
                clearAvatarBitmapCache()
                if (newId != 0 && newId != oldId) {
                    toast("头像已更新")
                } else {
                    toast("服务器还没更新头像，稍后再看", true)
                }
                onPhotoUpdated()
            } catch (e: Exception) {
                log("flow threw: ${e::class.simpleName}: ${e.message}")
                toast("换头像出错：${e.message ?: "未知错误"}", true)
            } finally {
                uploadingPhoto = false
            }
        }
    }

    return remember(uploadingPhoto) {
        ProfilePhotoPicker(uploading = uploadingPhoto) { pickPhoto.launch("image/*") }
    }
}
