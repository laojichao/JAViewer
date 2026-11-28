package io.github.javiewer.network.avmoo

import retrofit2.HttpException
import java.io.IOException

/**
 * 执行接口调用并校验业务状态码。
 *
 * 站点在 HTTP 200 下也可能返回 `code != 200`（例如参数缺失返回 400），
 * 此时 [AvmooResponse.data] 无效，必须显式判断，否则调用方会拿到空数据
 * 而不是明确的错误。
 *
 * @param block 具体的接口调用
 * @return 成功响应的业务数据
 * @throws IOException 网络失败、HTTP 异常或业务状态码非 200 时抛出
 */
suspend fun <T> callAvmoo(block: suspend () -> AvmooResponse<T>): T {
    val response = try {
        block()
    } catch (e: HttpException) {
        throw IOException("HTTP ${e.code()}", e)
    }
    if (!response.isSuccess) {
        throw IOException(response.message ?: "Request failed: ${response.code}")
    }
    return response.data ?: throw IOException("Empty response")
}
