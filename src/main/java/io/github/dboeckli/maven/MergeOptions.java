/*
 * Copyright 2026 dboeckli
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.github.dboeckli.maven;

record MergeOptions(ListMergeStrategy listMergeStrategy, NullHandling nullHandling, String keyIgnorePrefix,
        boolean preserveComments) {

    static final MergeOptions DEFAULTS = new MergeOptions(ListMergeStrategy.APPEND, NullHandling.KEEP, "", false);

    MergeOptions(ListMergeStrategy listMergeStrategy, NullHandling nullHandling, String keyIgnorePrefix) {
        this(listMergeStrategy, nullHandling, keyIgnorePrefix, false);
    }

    MergeOptions {
        keyIgnorePrefix = keyIgnorePrefix == null ? "" : keyIgnorePrefix;
    }

    enum ListMergeStrategy {

        APPEND, REPLACE, PREPEND, UNIQUE

    }

    enum NullHandling {

        KEEP, SKIP, REMOVE

    }

}
