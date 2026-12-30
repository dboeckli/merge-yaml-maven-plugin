def log = new File(basedir, 'build.log')
assert log.exists() : "Build log does not exist: $log"
assert log.getText('UTF-8').contains('Check failed:') : 'Missing expected check failure in build log'
assert log.getText('UTF-8').contains('is out of date') : 'Missing expected outdated message in build log'
def finalYaml = new File(basedir, 'target/final.yaml')
assert finalYaml.exists() : "File does not exist: $finalYaml"
assert !finalYaml.getText('UTF-8').contains('two') : 'Check mode must not write the changed output'
