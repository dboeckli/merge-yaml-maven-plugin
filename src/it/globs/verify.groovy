def finalYaml = new File(basedir, 'target/final.yaml')
assert finalYaml.exists() : "File does not exist: $finalYaml"
def expectedYaml = new File(basedir, 'expected.yaml')
assert finalYaml.getText('UTF-8').replace('\r\n', '\n').equals(expectedYaml.getText('UTF-8').replace('\r\n', '\n')) : "Unexpected content of: $finalYaml"

def log = new File(basedir, 'build.log')
assert log.exists() : "Build log does not exist: $log"
def logText = log.getText('UTF-8')
assert logText.contains('Merging YAML file 1/4:') : 'Missing first merge log entry'
assert logText.contains('Merging YAML file 4/4:') : 'Missing last merge log entry'
def order = ['glob/a.yaml', 'glob/b.yaml', 'nested/c.yml', 'dir/z.yaml']
def positions = order.collect { logText.indexOf(it) }
assert positions.every { it >= 0 } : "Missing expected file log entries: $positions"
assert positions == positions.sort(false) : "Unexpected merge order: $positions"
