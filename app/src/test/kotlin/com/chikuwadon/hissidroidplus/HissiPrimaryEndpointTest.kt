package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
class HissiPrimaryEndpointTest {
    @Test fun startsWithWorkingHttpEndpointInsteadOfWaitingHttpsTimeout(){
        assertEquals("http://hissi.org/read.php/android/20261023/Sm5GeVZTa3ow.html",
           HissiAdapter.resultUrl("android","20261023","JnFyVSkz0"))
    }
}
