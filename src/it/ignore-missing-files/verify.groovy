def finalYaml = new File(basedir, 'target/final.yaml')
assert finalYaml.exists() : "File does not exist: $finalYaml"
def expectedYaml = new File(basedir, 'expected.yaml')
assert finalYaml.getText('UTF-8').replace('\r\n', '\n').equals(expectedYaml.getText('UTF-8').replace('\r\n', '\n')) : "Unexpected content of: $finalYaml"

def log = new File(basedir, 'build.log')
assert log.exists() : "Build log does not exist: $log"
def logText = log.getText('UTF-8')
assert logText.contains('Skipping missing YAML file: src/main/yaml/missing.yaml') : 'Missing missing-file warning'
assert logText.contains('Skipping glob with no matches: src/main/yaml/empty/*.yaml') : 'Missing empty-glob warning'
assert logText.contains('Skipping directory without YAML files: src/main/yaml/emptydir') : 'Missing empty-directory warning'
