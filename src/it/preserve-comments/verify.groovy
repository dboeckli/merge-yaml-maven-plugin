def finalYaml = new File(basedir, 'target/final.yaml')
assert finalYaml.exists() : "File does not exist: $finalYaml"
def expectedYaml = new File(basedir, 'expected.yaml')
def finalYamlText = finalYaml.getText('UTF-8').replace('\r\n', '\n')
def expectedYamlText = expectedYaml.getText('UTF-8').replace('\r\n', '\n')
assert finalYamlText.equals(expectedYamlText) : "Unexpected content of: $finalYaml\n--- actual ---\n$finalYamlText\n--- expected ---\n$expectedYamlText"
