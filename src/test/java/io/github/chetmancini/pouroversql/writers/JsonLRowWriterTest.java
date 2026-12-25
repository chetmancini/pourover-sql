/*
Copyright 2019-present, Simon Data, Inc.

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at:
http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
 */

package io.github.chetmancini.pouroversql.writers;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class JsonLRowWriterTest {

    @Test
    public void writeQuery() throws Exception {
        Map<String, Object> test1 = new LinkedHashMap<>();
        test1.put("a", "abc");
        test1.put("b", 1);
        Map<String, Object> test2 = new LinkedHashMap<>();
        test2.put("a", "jkl");
        test2.put("b", 2);

        FileRowWriter subject = new JsonLRowWriter();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        subject.open(baos);

        subject.writeRow(test1);
        subject.writeRow(test2);
        subject.close();
        assertEquals(
                "{\"a\":\"abc\",\"b\":1}\n{\"a\":\"jkl\",\"b\":2}\n",
                baos.toString(StandardCharsets.UTF_8)
        );
    }
}
