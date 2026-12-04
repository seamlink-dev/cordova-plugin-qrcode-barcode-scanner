/* globals require */

/*!
 * Module dependencies.
 */

var cordova = require('./helper/cordova'),
    BarcodeScanner = require('../www/barcodescanner'),
    execSpy,
    execWin;

/*!
 * Specification.
 */

describe('phonegap-plugin-barcodescanner', function () {
    beforeEach(function () {
        execWin = jasmine.createSpy();
        execSpy = spyOn(cordova.required, 'cordova/exec').and.callFake(execWin);
    });

    describe('BarcodeScanner', function () {
      it("BarcodeScanner plugin should exist", function() {
          expect(BarcodeScanner).toBeDefined();
          expect(typeof BarcodeScanner == 'object').toBe(true);
      });

      it("should contain a scan function", function() {
          expect(BarcodeScanner.scan).toBeDefined();
          expect(typeof BarcodeScanner.scan == 'function').toBe(true);
      });

      it("should not contain an encode function", function() {
          expect(BarcodeScanner.encode).toBeUndefined();
          expect(BarcodeScanner.Encode).toBeUndefined();
      });
    });

    describe('BarcodeScanner instance', function () {
        describe('cordova.exec', function () {
            it('should call cordova.exec on next process tick', function (done) {
                BarcodeScanner.scan(function() {}, function() {}, {});
                setTimeout(function () {
                    expect(execSpy).toHaveBeenCalledWith(
                        jasmine.any(Function),
                        jasmine.any(Function),
                        'BarcodeScanner',
                        'scan',
                        jasmine.any(Object)
                    );
                    done();
                }, 100);
            });
        });
    });
});
