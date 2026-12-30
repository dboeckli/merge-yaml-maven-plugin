def finalYaml = new File(basedir, 'target/final.yaml')
assert finalYaml.exists() : "File does not exist: $finalYaml"
def expectedYaml = new File(basedir, 'expected.yaml')
assert finalYaml.getText('UTF-8').replace('\r\n', '\n').equals(expectedYaml.getText('UTF-8').replace('\r\n', '\n')) : "Unexpected content of: $finalYaml"

def log = new File(basedir, 'build.log')
assert log.exists() : "Build log does not exist: $log"
assert log.getText('UTF-8').contains('YAML output is up to date') : 'Missing check mode success message'
