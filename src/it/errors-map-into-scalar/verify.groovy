def log = new File(basedir, 'build.log')
assert log.exists() : "Build log does not exist: $log"
assert log.getText('UTF-8').contains('Cannot merge complex element into a simple element: foo') : "Missing expected error in build log"
assert !new File(basedir, 'target/final.yaml').exists() : "Output file should not be created"