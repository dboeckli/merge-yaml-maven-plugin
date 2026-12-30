def log = new File(basedir, 'build.log')
assert log.exists() : "Build log does not exist: $log"
assert log.getText('UTF-8').contains('Global tag is not allowed') : "Missing expected error in build log"
assert log.getText('UTF-8').contains('java.net.URL') : "Missing expected unsafe tag in build log"
assert !new File(basedir, 'target/final.yaml').exists() : "Output file should not be created"