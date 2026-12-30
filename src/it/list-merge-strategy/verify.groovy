['replace.yaml', 'prepend.yaml', 'unique.yaml'].each { expectedName ->
    def finalYaml = new File(basedir, "target/$expectedName")
    assert finalYaml.exists() : "File does not exist: $finalYaml"
    def expectedYaml = new File(basedir, expectedName)
    assert finalYaml.getText('UTF-8').replace('\r\n', '\n').equals(expectedYaml.getText('UTF-8').replace('\r\n', '\n')) : "Unexpected content of: $finalYaml"
}
assert true
