def finalYaml = new File(basedir, 'config/final.yaml')
assert finalYaml.exists() : "File does not exist: $finalYaml"
def expectedYaml = new File(basedir, 'expected.yaml')
assert finalYaml.getText('UTF-8').replace('\r\n', '\n').equals(expectedYaml.getText('UTF-8').replace('\r\n', '\n')) : "Unexpected content of: $finalYaml"
assert !new File(basedir, 'target/final.yaml').exists() : 'Output should be resolved against baseDir'
